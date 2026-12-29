package com.celestialascent.datagen;

import com.celestialascent.CelestialAscent;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.guide.WeaponNumbers;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LangGen extends LanguageProvider {
    public LangGen(PackOutput out) {
        super(out, CelestialAscent.MODID, "en_us");
    }

    private static String title(String id) {
        StringBuilder sb = new StringBuilder();
        for (String w : id.split("_")) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** All English entries, collected without writing a file (used to check the German translation). */
    static Map<String, String> english() {
        Map<String, String> out = new LinkedHashMap<>();
        new LangGen(null) {
            @Override
            public void add(String key, String value) {
                if (out.put(key, value) != null) throw new IllegalStateException("Duplicate key " + key);
            }
        }.addTranslations();
        return out;
    }

    /**
     * Every key {@link #firstAscendant()} writes, in its order, collected without writing a file: his texts' test
     * (AscendantTextTests) requires each on its list, his hints too, whose keys carry neither his id nor the Zenith's.
     */
    public static List<String> firstAscendantKeys() {
        List<String> out = new ArrayList<>();
        LangGen keys = new LangGen(null) {
            @Override
            public void add(String key, String value) {
                out.add(key);
            }
        };
        keys.firstAscendant();
        return List.copyOf(out);
    }

    @Override
    protected void addTranslations() {
        add("itemGroup.celestialascent", "Celestial Ascent");
        add("key.categories.celestialascent", "Celestial Ascent");
        add("key.celestialascent.ability", "Armor Ability");
        add("key.celestialascent.toggle", "Second Armor Ability");

        // ---- economy ----
        for (CoinTier t : CoinTier.values()) add(Economy.coin(t), title(t.id));
        add(Economy.BANK_COUNTER.get(), "Bank Counter");
        add(Economy.SHOP_STALL.get(), "Shop Stall");
        add(Economy.TITAN_ANVIL.get(), "Titan Anvil");
        add(Economy.RELIC_PEDESTAL.get(), "Relic Pedestal");
        add(Economy.CELESTIAL_CRYSTAL.get(), "Celestial Crystal");
        add("entity.minecraft.villager.celestialascent.banker", "Banker");
        add("entity.minecraft.villager.celestialascent.titansmith", "Titansmith");
        add("entity.minecraft.villager.celestialascent.relic_dealer", "Relic Dealer");
        add("tooltip.celestialascent.coin_value", "Worth %s");
        add("tooltip.celestialascent.coin_stack", "Stack: %s");
        add("container.celestialascent.bank", "Bank");
        add("container.celestialascent.shop", "%s's Shop");
        add("container.celestialascent.shop_manage", "Manage Shop");
        add("gui.celestialascent.balance", "Balance: %s");
        add("gui.celestialascent.carried", "Carried: %s");
        add("gui.celestialascent.withdraw", "Withdraw one %s (%s)\nShift-click: withdraw ten");
        add("gui.celestialascent.deposit_all", "Deposit All Coins");
        add("gui.celestialascent.price", "Price per bundle");
        add("gui.celestialascent.bundle", "Bundle: %s");
        add("gui.celestialascent.buy", "Buy");
        add("gui.celestialascent.sold_out", "Sold out");
        add("gui.celestialascent.in_stock", "In stock: %s");
        add("message.celestialascent.shop_sold", "%s bought %s × %s from your shop for %s");
        add("message.celestialascent.shop_own_shop", "You can't buy from your own shop");
        add("message.celestialascent.shop_out_of_stock", "This shop is out of stock");
        add("message.celestialascent.shop_cannot_afford", "You can't afford this (coins or bank balance)");

        add(com.celestialascent.economy.Economy.QUEST_BOARD.get(), "Quest Board");
        add("container.celestialascent.quest_board", "Quest Board");
        add("gui.celestialascent.deliver", "Deliver");
        add("gui.celestialascent.quest_done", "Done");
        add("gui.celestialascent.quest_line", "Bring %s × %s");
        add("message.celestialascent.quest_missing", "You need %s × %s");
        add("message.celestialascent.prosperity", "Village prosperity: %s (next building at %s)");
        add("message.celestialascent.village_grew", "The village has grown: a new %s was built!");
        add("message.celestialascent.stall_rented", "You rented this stall. Right-click to stock it.");
        add("message.celestialascent.stall_unclaimed", "Unclaimed stall. Sneak + right-click to rent it for %s");
        add("building.celestialascent.market_stall", "Market Stall");
        add("building.celestialascent.lamp_post", "Lamp Post");
        add("building.celestialascent.cottage", "Cottage");
        add("building.celestialascent.bank_kiosk", "Bank Kiosk");
        add("building.celestialascent.garden", "Garden");
        add("building.celestialascent.fountain", "Fountain");
        add("building.celestialascent.watchtower", "Watchtower");
        add("building.celestialascent.smithy", "Smithy");

        // ---- titans ----
        add(Titans.TITAN_SHARD.get(), "Titan Shard");
        for (Element e : Element.values()) {
            String el = title(e.key);
            add("element.celestialascent." + e.key, el);
            add(Titans.CORES.get(e).get(), el + " Titan Core");
            add(Titans.SIGILS.get(e).get(), el + " Sigil");
            add(Titans.ALTARS.get(e).get(), el + " Shrine Altar");
            add("entity.celestialascent." + e.key + "_titan", el + " Titan");
            add("filled_map.celestialascent." + e.key + "_shrine", el + " Shrine Map");
        }
        add(Titans.HELMET.get(), "Titan Helmet");
        add(Titans.CHESTPLATE.get(), "Titan Chestplate");
        add(Titans.LEGGINGS.get(), "Titan Leggings");
        add(Titans.BOOTS.get(), "Titan Boots");
        add(Titans.TITAN_FORGE.get(), "Titan Forge");
        add(Titans.COOLED_MAGMA.get(), "Cooled Magma");
        add(Titans.FROST_SHARDLING.get(), "Frost Shardling");
        add("container.celestialascent.titan_forge", "Titan Forge");
        add("item.celestialascent.titan_infused", "%s-Infused %s");
        add("tooltip.celestialascent.element", "Element: %s");
        add("tooltip.celestialascent.no_element", "Not infused");
        add("tooltip.celestialascent.sigil", "Use on a %s to summon its titan");
        add("tooltip.celestialascent.set.titan", "Titan Set (all 4 pieces):");
        add("tooltip.celestialascent.set.titan.1", "Each element: level I on one piece, II on two");
        add("tooltip.celestialascent.set.titan.2", "Frost: freeze immunity, frost walking, chills attackers");
        add("tooltip.celestialascent.set.titan.3", "Tide: water breathing, fast swimming, dolphin's grace");
        add("tooltip.celestialascent.set.titan.4", "Storm: speed, lightning strikes back at attackers");
        add("tooltip.celestialascent.set.titan.5", "Magma: fire immunity, lava walking, burns attackers");
        add("message.celestialascent.wrong_sigil", "This altar answers to a different element");
        add("message.celestialascent.titan_present", "A titan already stirs here");
        add("message.celestialascent.altar_cooldown", "The altar is recovering (%s min)");
        add("message.celestialascent.titan_awakens", "The %s awakens!");

        // ---- empire ----
        add(com.celestialascent.empire.Empire.DRAGON_HEART.get(), "Dragon Heart");
        add(com.celestialascent.empire.Empire.IMPERIAL_PLATING.get(), "Imperial Plating");
        add(com.celestialascent.empire.Empire.ENDER_GEAR.get(), "Ender Gear");
        add(com.celestialascent.empire.Empire.COLOSSUS_CORE.get(), "Colossus Core");
        add(com.celestialascent.empire.Empire.IMPERIAL_SEAL.get(), "Imperial Seal");
        add(com.celestialascent.empire.Empire.HELMET.get(), "Imperial Helmet");
        add(com.celestialascent.empire.Empire.CHESTPLATE.get(), "Imperial Chestplate");
        add(com.celestialascent.empire.Empire.LEGGINGS.get(), "Imperial Leggings");
        add(com.celestialascent.empire.Empire.BOOTS.get(), "Imperial Boots");
        add(com.celestialascent.empire.Empire.PYLON.get(), "Imperial Pylon");
        add(com.celestialascent.empire.Empire.IMPERIAL_BARRIER.get(), "Imperial Barrier");
        add(com.celestialascent.empire.Empire.THRONE.get(), "Empty Throne");
        add(com.celestialascent.empire.Empire.IMPERIAL_FORGE.get(), "Imperial Forge");
        add("container.celestialascent.imperial_forge", "Imperial Forge");
        add("entity.celestialascent.sentinel_construct", "Sentinel Construct");
        add("entity.celestialascent.ender_colossus", "Ender Colossus");
        add("entity.celestialascent.ender_merchant", "Ender Merchant");
        add("tooltip.celestialascent.set.imperial", "Imperial Set (all 4 pieces):");
        add("tooltip.celestialascent.set.imperial.1", "Ender Blink: press the Armor Ability key (H)");
        add("tooltip.celestialascent.set.imperial.2", "Endermen stay calm; +1 reach");
        add("message.celestialascent.dragon_heart", "The dragon's heart still beats. The Lost Ender Empire stirs on the outer islands...");
        add("message.celestialascent.pylon_guarded", "A Sentinel Construct guards this pylon");
        add("message.celestialascent.pylon_needs", "To restore this pylon bring %s Imperial Plating, %s Purpur Blocks and %s");
        add("message.celestialascent.pylon_restore.craft", "The Pylon of Craft blazes to life! The Imperial Forge is yours.");
        add("message.celestialascent.pylon_restore.trade", "The Pylon of Trade glows. An Ender Merchant steps out of the void.");
        add("message.celestialascent.pylon_restore.throne", "The Pylon of the Throne roars. The Throne Hall's barrier falls!");
        add("message.celestialascent.pylon_restored.craft", "Pylon of Craft (restored)");
        add("message.celestialascent.pylon_restored.trade", "Pylon of Trade (restored)");
        add("message.celestialascent.pylon_restored.throne", "Pylon of the Throne (restored)");
        add("message.celestialascent.throne_hint", "The throne hungers for a Dragon Heart");
        add("message.celestialascent.colossus_awakens", "The Ender Colossus rises from the Empty Throne!");

        // ---- stars & abyss ----
        add(com.celestialascent.stars.Stars.STARSTONE.get(), "Starstone");
        add(com.celestialascent.stars.Stars.STARLIT_STARSTONE.get(), "Starlit Starstone");
        add(com.celestialascent.stars.Stars.STARSTONE_BRICKS.get(), "Starstone Bricks");
        add(com.celestialascent.stars.Stars.STARDUST_ORE.get(), "Stardust Ore");
        add(com.celestialascent.stars.Stars.STAR_CRYSTAL.get(), "Star Crystal");
        add(com.celestialascent.stars.Stars.STAR_GATE_FRAME.get(), "Star Gate Frame");
        add(com.celestialascent.stars.Stars.STAR_GATE_PEDESTAL.get(), "Star Gate Pedestal");
        add(com.celestialascent.stars.Stars.STAR_PORTAL.get(), "Star Portal");
        add(com.celestialascent.stars.Stars.STARDUST.get(), "Stardust");
        add(com.celestialascent.stars.Stars.DORMANT_STAR_CORE.get(), "Dormant Star Core");
        add(com.celestialascent.stars.Stars.STAR_CORE.get(), "Star Core");
        add(com.celestialascent.stars.Stars.STAR_COMPASS.get(), "Star Compass");
        add(com.celestialascent.stars.Stars.HELMET.get(), "Stellar Helmet");
        add(com.celestialascent.stars.Stars.CHESTPLATE.get(), "Stellar Chestplate");
        add(com.celestialascent.stars.Stars.LEGGINGS.get(), "Stellar Leggings");
        add(com.celestialascent.stars.Stars.BOOTS.get(), "Stellar Boots");
        add(com.celestialascent.stars.Stars.SERAPH_ALTAR.get(), "Seraph Altar");
        add(com.celestialascent.stars.Stars.LEVIATHAN_ALTAR.get(), "Leviathan Altar");
        add(com.celestialascent.stars.Stars.HERALD_ALTAR.get(), "Herald Altar");
        add(com.celestialascent.stars.Stars.SKY_ALTAR.get(), "Sky Altar");
        add(com.celestialascent.abyss.Abyss.ABYSSAL_STONE.get(), "Abyssal Stone");
        add(com.celestialascent.abyss.Abyss.VOID_ESSENCE_ORE.get(), "Void Essence Ore");
        add(com.celestialascent.abyss.Abyss.VOID_ESSENCE.get(), "Void Essence");
        add(com.celestialascent.abyss.Abyss.VOID_HEART.get(), "Void Heart");
        add(com.celestialascent.abyss.Abyss.PRIMORDIAL_CORE.get(), "Primordial Core");
        add(com.celestialascent.abyss.Abyss.ABYSSAL_BEACON.get(), "Abyssal Beacon");
        add(com.celestialascent.abyss.Abyss.ASCENSION_PEARL.get(), "Ascension Pearl");
        add(com.celestialascent.abyss.Abyss.VOID_HELMET.get(), "Void Helmet");
        add(com.celestialascent.abyss.Abyss.VOID_CHESTPLATE.get(), "Void Chestplate");
        add(com.celestialascent.abyss.Abyss.VOID_LEGGINGS.get(), "Void Leggings");
        add(com.celestialascent.abyss.Abyss.VOID_BOOTS.get(), "Void Boots");
        add(com.celestialascent.abyss.Abyss.ASC_HELMET.get(), "Ascendant Crown");
        add(com.celestialascent.abyss.Abyss.ASC_CHESTPLATE.get(), "Ascendant Chestplate");
        add(com.celestialascent.abyss.Abyss.ASC_LEGGINGS.get(), "Ascendant Leggings");
        add(com.celestialascent.abyss.Abyss.ASC_BOOTS.get(), "Ascendant Boots");
        add(com.celestialascent.abyss.Abyss.VOID_INFUSER.get(), "Void Infuser");
        add(com.celestialascent.abyss.Abyss.ASCENSION_ALTAR.get(), "Ascension Altar");
        add("container.celestialascent.sky_altar", "Sky Altar");
        add("container.celestialascent.void_infuser", "Void Infuser");
        add("container.celestialascent.ascension_altar", "Ascension Altar");
        add("gui.celestialascent.needs_night_sky", "Needs the open night sky");
        add("gui.celestialascent.resets_stage", "Upgrading resets it to stage I");
        add("entity.celestialascent.astral_seraph", "Astral Seraph");
        add("entity.celestialascent.nebula_leviathan", "Nebula Leviathan");
        add("entity.celestialascent.sun_herald", "Sun Herald");
        add("entity.celestialascent.void_sovereign", "Void Sovereign");
        add("entity.celestialascent.void_wraith", "Void Wraith");
        add("entity.celestialascent.warning_zone", "Warning Zone");
        add("tooltip.celestialascent.set.stellar", "Stellar Set (all 4 pieces):");
        add("tooltip.celestialascent.set.stellar.1", "Star glide: fall gently (sneak to drop)");
        add("tooltip.celestialascent.set.stellar.2", "Regeneration under the night sky");
        add("tooltip.celestialascent.set.stellar.3", "Night vision (toggle with G)");
        add("tooltip.celestialascent.set.void", "Void Set (all 4 pieces):");
        add("tooltip.celestialascent.set.void.1", "Void Dash: press the Armor Ability key (H)");
        add("tooltip.celestialascent.set.void.2", "Immune to wither and darkness; +2 hearts, +10% speed");
        add("tooltip.celestialascent.set.void.3", "The void cannot claim you");
        add("tooltip.celestialascent.set.ascendant", "Ascendant Set (all 4 pieces):");
        add("tooltip.celestialascent.set.ascendant.1", "Creative flight, +10 hearts, +6 damage, +25% speed, +2 reach");
        add("tooltip.celestialascent.set.ascendant.2", "Immune to fire, lava, falling, drowning, freezing, wither and the void");
        add("tooltip.celestialascent.set.ascendant.3", "Never hungry; constant Regeneration II; unbreakable");
        add("tooltip.celestialascent.set.ascendant.4", "All four titan elements at level II");
        add("tooltip.celestialascent.set.ascendant.5", "H: Ender Blink · Sneak+H: Void Dash · G: night vision");
        add("tooltip.celestialascent.set2.titan", "Any 2 pieces: each worn element at level I");
        add("tooltip.celestialascent.set2.imperial", "Any 2 pieces: +0.5 reach");
        add("tooltip.celestialascent.set2.stellar", "Any 2 pieces: slow falling while sneaking in the air (not with the full set)");
        add("tooltip.celestialascent.set2.void", "Any 2 pieces: immune to darkness");
        add("tooltip.celestialascent.set2.ascendant", "Any 2 pieces: +2 hearts");
        add("message.celestialascent.altar_requires", "You must first defeat the %s");
        add("message.celestialascent.altar_offer", "Offer %s × %s to the altar");
        add("message.celestialascent.gate_head", "The dragon head settles on the pedestal. Now present the Imperial Seal.");
        add("message.celestialascent.gate_needs_head", "The pedestal awaits a Dragon Head");
        add("message.celestialascent.gate_needs_seal", "Present the Imperial Seal to open the gate");
        add("message.celestialascent.gate_open", "The Star Gate opens onto the Fallen Stars!");
        add("message.celestialascent.compass_spins", "The needle spins wildly. It only works in the End.");
        add("message.celestialascent.compass_nothing", "No Star Gate answers the compass");
        add("message.celestialascent.compass_searching", "The compass needle wavers, still searching...");
        add("filled_map.celestialascent.uncharted", "Still being charted...");
        add("filled_map.celestialascent.ruined_capital", "Ruined Capital Map");
        add("filled_map.celestialascent.nothing", "No shrine within reach");
        add("message.celestialascent.compass_points", "A Star Gate lies %s, %s blocks away");
        add("direction.celestialascent.north", "north");
        add("direction.celestialascent.north_east", "north-east");
        add("direction.celestialascent.east", "east");
        add("direction.celestialascent.south_east", "south-east");
        add("direction.celestialascent.south", "south");
        add("direction.celestialascent.south_west", "south-west");
        add("direction.celestialascent.west", "west");
        add("direction.celestialascent.north_west", "north-west");
        add("message.celestialascent.night_vision_on", "Night vision on");
        add("message.celestialascent.night_vision_off", "Night vision off");
        add("message.celestialascent.abyss_rejects", "The void below rejects you. Defeat the Sun Herald first.");
        add("message.celestialascent.abyss_enter", "You fall through the bottom of the stars... into the Abyss.");
        add("message.celestialascent.beacon_deeper", "The beacon only answers deep in the Abyss (below y=40)");
        add("message.celestialascent.sovereign_awakens", "THE VOID SOVEREIGN AWAKENS");
        add("message.celestialascent.sovereign_phase_1", "The Sovereign calls the wraiths of the deep!");
        add("message.celestialascent.sovereign_phase_3", "THE UNMAKING HAS BEGUN");

        // ---- progression ----
        add("message.celestialascent.boss_defeated", "%s has been defeated!");
        add("message.celestialascent.constellation", "A new constellation appears in your night sky: %s");
        add("constellation.celestialascent.frost", "The Glacier Crown");
        add("constellation.celestialascent.tide", "The Leviathan's Wake");
        add("constellation.celestialascent.storm", "The Thunder Spear");
        add("constellation.celestialascent.magma", "The Ember Heart");
        add("constellation.celestialascent.dragon", "The Last Dragon");
        add("constellation.celestialascent.colossus", "The Fallen Throne");
        add("constellation.celestialascent.seraph", "The Astral Wing");
        add("constellation.celestialascent.leviathan", "The Nebula Coil");
        add("constellation.celestialascent.herald", "The Sun's Herald");
        add("constellation.celestialascent.sovereign", "The Void Sovereign");

        // ---- boss stages ----
        add("boss.celestialascent.frost_titan.stage2", "Glacial Wrath");
        add("boss.celestialascent.frost_titan.stage3", "Absolute Zero");
        add("boss.celestialascent.tide_titan.stage2", "Rising Tide");
        add("boss.celestialascent.tide_titan.stage3", "Tsunami");
        add("boss.celestialascent.storm_titan.stage2", "Gathering Storm");
        add("boss.celestialascent.storm_titan.stage3", "Tempest");
        add("boss.celestialascent.magma_titan.stage2", "Molten Core");
        add("boss.celestialascent.magma_titan.stage3", "Cataclysm");
        add("boss.celestialascent.sentinel_construct.stage2", "Overclocked");
        add("boss.celestialascent.sentinel_construct.stage3", "Overload");
        add("boss.celestialascent.ender_colossus.stage2", "Rift Walker");
        add("boss.celestialascent.ender_colossus.stage3", "Gravity Collapse");
        add("boss.celestialascent.astral_seraph.stage2", "Radiant Wings");
        add("boss.celestialascent.astral_seraph.stage3", "Crystal Choir");
        add("boss.celestialascent.nebula_leviathan.stage2", "Starving Deep");
        add("boss.celestialascent.nebula_leviathan.stage3", "Devourer of Stars");
        add("boss.celestialascent.sun_herald.stage2", "Eclipse");
        add("boss.celestialascent.sun_herald.stage3", "Supernova");
        add("boss.celestialascent.void_sovereign.stage2", "The Deep Calls");
        add("boss.celestialascent.void_sovereign.stage3", "The Unmaking");
        // Each boss's own entries (epithet, ...) in its own method below, so parallel work on bosses does not conflict.
        frostTitan();
        tideTitan();
        stormTitan();
        magmaTitan();
        sentinelConstruct();
        enderColossus();
        astralSeraph();
        nebulaLeviathan();
        sunHerald();
        voidSovereign();
        firstAscendant();
        difficulty();
        ascension();
        trial();
        zenith();
        BuildLang.en(this::add);

        // ---- attack hints ----
        add("message.celestialascent.hint.absolute_zero", "Keep moving or freeze!");
        add("message.celestialascent.hint.tsunami", "Jump over the wave!");
        add("message.celestialascent.hint.tempest", "Find a gap in the lightning ring!");
        add("message.celestialascent.hint.cataclysm", "Stay off the glowing cracks!");
        add("message.celestialascent.hint.crystal_choir", "Break the crystals before they heal it!");
        add("message.celestialascent.hint.devour", "Run from its maw!");
        add("message.celestialascent.hint.grounding_pulse", "Grounding pulse: get down!");

        // ---- stages: banner, armor evolution ----
        add("boss.celestialascent.banner", "STAGE %s");
        add("boss.celestialascent.exhausted", "Exhausted");
        add("boss.celestialascent.defeated", "Defeated");
        add("tooltip.celestialascent.stage", "Stage %s");
        add("tooltip.celestialascent.max_stage", "Fully evolved");
        add("tooltip.celestialascent.stage_ward", "Stage ward: %s%% less damage taken");
        add("tooltip.celestialascent.resonance", "%s / %s resonance");
        add("tooltip.celestialascent.ready", "Ready to evolve at: %s");
        add("tooltip.celestialascent.resonance_hint", "Fight while wearing it to fill its resonance");
        add("message.celestialascent.resonance_full", "%s is resonating! Complete its evolution at: %s");
        add("message.celestialascent.evolved", "%s reached stage %s!");
        add("tooltip.celestialascent.set_stage.titan.2", "Set stage %s: every element counts one level higher");
        add("tooltip.celestialascent.set_stage.titan.3", "Set stage %s: permanent Resistance I");
        add("tooltip.celestialascent.set_stage.titan.4", "Set stage %s: Titan Stride - a sprinting jump lands with a shockwave of your elements");
        add("tooltip.celestialascent.set_stage.titan.5", "Set stage %s: Primal Force (G) - strike with all your elements at once");
        add("tooltip.celestialascent.set_stage.imperial.2", "Set stage %s: blink 16 blocks, every 4 s");
        add("tooltip.celestialascent.set_stage.imperial.3", "Set stage %s: blink 20 blocks, every 3.2 s, shockwave on arrival");
        add("tooltip.celestialascent.set_stage.imperial.4", "Set stage %s: blink 24 blocks, every 2.55 s; Afterimage - monsters chase the image you leave");
        add("tooltip.celestialascent.set_stage.imperial.5", "Set stage %s: blink 28 blocks, every 2.05 s; Imperial Command (G) - two allied sentinels");
        add("tooltip.celestialascent.set_stage.stellar.2", "Set stage %s: Regeneration II under the night sky");
        add("tooltip.celestialascent.set_stage.stellar.3", "Set stage %s: falling stars strike your attackers at night");
        add("tooltip.celestialascent.set_stage.stellar.4", "Set stage %s: Daylight Stars - the falling stars strike by day too, half as often");
        add("tooltip.celestialascent.set_stage.stellar.5", "Set stage %s: Supernova (H) - a ring of starlight that blinds monsters");
        add("tooltip.celestialascent.set_stage.void.2", "Set stage %s: Void Dash every 3.2 s");
        add("tooltip.celestialascent.set_stage.void.3", "Set stage %s: Void Dash every 2.55 s, tears through monsters");
        add("tooltip.celestialascent.set_stage.void.4", "Set stage %s: Void Dash every 2.05 s; Void Rift - the dash leaves a rift that pulls monsters in");
        add("tooltip.celestialascent.set_stage.void.5", "Set stage %s: Void Dash every 1.65 s; Void Shroud - cheat death once every 5 minutes");
        add("tooltip.celestialascent.set_stage.ascendant.2", "Set stage %s: farther blink, faster dash");
        add("tooltip.celestialascent.set_stage.ascendant.3", "Set stage %s: allies near you regenerate");
        add("tooltip.celestialascent.set_stage.ascendant.4", "Set stage %s: Crown - allies within 8 blocks deal +10%% damage");
        add("tooltip.celestialascent.set_stage.ascendant.5", "Set stage %s: Four Seals - four realm seals each absorb a hit");

        // ---- weapons, enchantments, consumables ----
        add("item.celestialascent.titan_sword", "Titan Sword");
        add("item.celestialascent.titan_battleaxe", "Titan Battleaxe");
        add("item.celestialascent.titan_multitool", "Titan Multitool");
        add("item.celestialascent.titan_bow", "Titan Bow");
        add("item.celestialascent.titan_crossbow", "Titan Crossbow");
        add("item.celestialascent.imperial_sword", "Imperial Sword");
        add("item.celestialascent.imperial_battleaxe", "Imperial Battleaxe");
        add("item.celestialascent.imperial_multitool", "Imperial Multitool");
        add("item.celestialascent.imperial_bow", "Imperial Bow");
        add("item.celestialascent.imperial_crossbow", "Imperial Crossbow");
        add("item.celestialascent.stellar_sword", "Stellar Sword");
        add("item.celestialascent.stellar_battleaxe", "Stellar Battleaxe");
        add("item.celestialascent.stellar_multitool", "Stellar Multitool");
        add("item.celestialascent.stellar_bow", "Stellar Bow");
        add("item.celestialascent.stellar_crossbow", "Stellar Crossbow");
        add("item.celestialascent.void_sword", "Void Sword");
        add("item.celestialascent.void_battleaxe", "Void Battleaxe");
        add("item.celestialascent.void_multitool", "Void Multitool");
        add("item.celestialascent.void_bow", "Void Bow");
        add("item.celestialascent.void_crossbow", "Void Crossbow");
        add("item.celestialascent.ascendant_sword", "Ascendant Sword");
        add("item.celestialascent.ascendant_battleaxe", "Ascendant Battleaxe");
        add("item.celestialascent.ascendant_multitool", "Ascendant Multitool");
        add("item.celestialascent.ascendant_bow", "Ascendant Bow");
        add("item.celestialascent.ascendant_crossbow", "Ascendant Crossbow");
        add("item.celestialascent.celestial_oil", "Celestial Oil");
        add("effect.celestialascent.steadfast", "Steadfastness");
        add("effect.celestialascent.grounded", "Grounded");
        add("death.attack.celestialascent.boss_hazard", "%1$s was caught in the onslaught of %2$s");
        add("item.minecraft.potion.effect.steadfast", "Potion of Steadfastness");
        add("item.minecraft.splash_potion.effect.steadfast", "Splash Potion of Steadfastness");
        add("item.minecraft.lingering_potion.effect.steadfast", "Lingering Potion of Steadfastness");
        add("item.minecraft.tipped_arrow.effect.steadfast", "Arrow of Steadfastness");
        add("enchantment.celestialascent.celestial_bane", "Celestial Bane");
        add("enchantment.celestialascent.stage_breaker", "Stage Breaker");
        add("enchantment.celestialascent.starward", "Starward");
        add("enchantment.celestialascent.resonance", "Resonance");
        add("enchantment.celestialascent.celestial_bane.desc", "More damage against bosses: the Elemental Titans, the bosses of the ladder, the Ender Dragon and the Wither.");
        add("enchantment.celestialascent.stage_breaker.desc", "Right after a boss reaches a new stage, your hits on it do more damage for a few seconds.");
        add("enchantment.celestialascent.starward.desc", "Less damage from the attacks of Celestial Ascent bosses (6% per level, at most 40% for all pieces together).");
        add("enchantment.celestialascent.resonance.desc", "The item gains 25% more resonance per level, so it evolves sooner.");
        add("tooltip.celestialascent.ability.multitool", "Mines like a pickaxe, an axe and a shovel");
        add("tooltip.celestialascent.ability.multitool_speed", "Evolution: +%s mining speed");
        add("tooltip.celestialascent.ability.frost", "Frost: hits slow the target (Slowness II, %s s)");
        add("tooltip.celestialascent.ability.tide", "Tide: +%s knockback, +%s damage to wet targets");
        add("tooltip.celestialascent.ability.storm", "Storm: %s%% chance to arc to %s enemies (%s%% damage)");
        add("tooltip.celestialascent.ability.magma", "Magma: hits set the target on fire for %s s");
        add("tooltip.celestialascent.ability.ender_strike", "Ender Strike: right-click to dash %s blocks and strike (%s s)");
        add("tooltip.celestialascent.ability.falling_star", "Night crits call a falling star: %s damage (every %s s)");
        add("tooltip.celestialascent.ability.falling_star_any", "Crits call a falling star, day or night: %s damage (%s s)");
        add("tooltip.celestialascent.ability.ender_arrow", "Ender Arrow: a full shot jumps to your target, up to %s blocks (%s s)");
        add("tooltip.celestialascent.ability.falling_star_shot", "Full shots at night call a falling star: %s damage (every %s s)");
        add("tooltip.celestialascent.ability.falling_star_shot_any", "Full shots call a falling star, day or night: %s damage (%s s)");
        add("tooltip.celestialascent.ability.void", "Void: hits ignore %s%% of the armor, %s%% of the damage heals you");
        add("tooltip.celestialascent.shot.bow", "Full shot: %s damage, %s s to draw");
        add("tooltip.celestialascent.shot.crossbow", "Shot: %s damage, %s s to load");
        add("tooltip.celestialascent.ability.area_mining", "Sneak + right-click in the air: 3×3 mining (%s)");
        add("tooltip.celestialascent.on", "on");
        add("tooltip.celestialascent.off", "off");
        add("tooltip.celestialascent.ability.ore_sense", "Mining an ore reveals ores within %s blocks (%s s)");
        add("tooltip.celestialascent.ability.direct_drops", "Drops go straight into your inventory");
        add("tooltip.celestialascent.strong_all", "Strong against: every boss (+%s%%)");
        add("tooltip.celestialascent.strong_against", "Strong against: %s");
        add("tooltip.celestialascent.resisted_by", "Resisted by: %s");
        add("tooltip.celestialascent.resonance_hint_weapon", "Defeat monsters with it to fill its resonance");
        add("tooltip.celestialascent.resonance_hint_tool", "Defeat monsters with it or mine ores to fill its resonance");
        add("tooltip.celestialascent.oiled", "Celestial Oil: %s");
        add("tooltip.celestialascent.celestial_oil", "Coats a weapon or tool for %s minutes: 25%% more damage against bosses");
        add("tooltip.celestialascent.celestial_oil.use", "Right-click while your other hand holds the weapon");
        add("message.celestialascent.area_mining.on", "3×3 mining on");
        add("message.celestialascent.area_mining.off", "3×3 mining off");
        add("message.celestialascent.oil_applied", "%s is coated in Celestial Oil (%s min)");
        add("message.celestialascent.oil_needs_weapon", "Hold a weapon or tool in your other hand");
        add("message.celestialascent.oil_expired", "The oil on %s has worn off");
        add("jei.celestialascent.drop_book", "%s%% chance: an enchanted book");
        add("jei.celestialascent.drop_book_low", "Celestial Bane, Stage Breaker, Starward or Resonance, lower half of their levels");
        add("jei.celestialascent.drop_book_high", "Celestial Bane, Stage Breaker, Starward or Resonance, up to their highest level");
        add("jei.celestialascent.info.weapons", "Forged at the same stations as the armor, starting from a netherite sword, axe or pickaxe, a bow or a crossbow, each step costing what that tier's helmet costs. Enchantments and names carry over.\n\nLike armor, weapons evolve through five stages: defeat monsters with them to fill their resonance (600, 1,800, 4,000, then 8,000), then complete the evolution where the tier's armor does (stage V at the Ascension Altar). Each stage adds damage (the multitool: mining speed), strengthens its ability and changes its look.");
        // JEI's pages of one kind alone; {name}: a number of the code (guide.WeaponNumbers)
        add("jei.celestialascent.info.bow", WeaponNumbers.en("The tooltip shows what a full shot deals, however far the arrow flies. A full draw takes {draw} s, and you walk at {walk}% of your speed while drawing.\n\nAn arrow is a hit of the bow it came from: its ability, enchantments, sockets, Celestial Oil and what its perks add to the damage count, even if you hold something else by then. From your off hand its perks and sockets do nothing.\n\nAs in normal Minecraft, arrows can't hurt an Enderman, the Wither below half its health or the Ender Dragon while it sits."));
        add("jei.celestialascent.info.crossbow", WeaponNumbers.en("The tooltip shows what a shot deals, however far the bolt flies; a player takes {player_bolt}% of it. Loading takes {load} s (less with Quick Charge), and after a bolt the next one waits {gap} s, even from another crossbow. It shoots every kind of arrow, but no fireworks.\n\nA bolt is a hit of the crossbow it came from: its ability, enchantments, sockets, Celestial Oil and what its perks add to the damage count, even if you hold something else by then. From your off hand its perks and sockets do nothing.\n\nAs in normal Minecraft, bolts can't hurt an Enderman, the Wither below half its health or the Ender Dragon while it sits."));
        add("jei.celestialascent.info.weaknesses", "Weak to (1.5x damage), resists (0.5x):\nFrost Titan: Magma weapons; resists Frost\nMagma Titan: Frost weapons; resists Magma\nTide Titan: Storm weapons; resists Tide\nStorm Titan: Tide weapons; resists Storm\nSentinel Construct, Ender Colossus: Storm weapons\nAstral Seraph, Nebula Leviathan, Sun Herald: Imperial weapons\nVoid Sovereign: Stellar weapons\n\nAscendant weapons do 1.25x against every boss. What counts is the weapon in your main hand or, for an arrow or bolt, the bow or crossbow of this mod you shot it with. A single hit still takes at most 8% of a boss's health.");
        add("jei.celestialascent.info.celestial_oil", "Right-click with the oil while your other hand holds a weapon or tool (any sword, axe, pickaxe, shovel, hoe, mace or trident works; of bows and crossbows only this mod's). For 5 minutes it does 25% more damage against bosses; it glints while the oil lasts and the tooltip shows the time left.\n\nCrafted from a Titan Shard, blaze powder and a glass bottle (makes 2).");
        add("jei.celestialascent.info.steadfast", "Steadfastness takes 40% off the damage of boss ultimate attacks, the big stage-3 attacks your action bar warns you about. Other attacks are not affected.\n\nBrew a Titan Shard into an Awkward Potion (3:00); add redstone for 8:00. Splash and lingering versions work as usual.");

        // ---- codex ----
        add(com.celestialascent.guide.Guide.CODEX.get(), "Celestial Codex");
        add("tooltip.celestialascent.codex", "Right-click to read");
        add("message.celestialascent.codex_given", "You received the Celestial Codex. Right-click it to see what to do next.");
        for (var e : com.celestialascent.guide.GuideBook.strings().entrySet()) add(e.getKey(), e.getValue()[0]);

        // ---- ruins ----
        add(com.celestialascent.ruins.Ruins.LORE_TABLET.get(), "Ancient Tablet");
        add("tooltip.celestialascent.lore_blank", "Worn smooth, no inscription");
        add("message.celestialascent.lore_read", "Inscription copied into your Codex: %s");
        add("message.celestialascent.lore_worn", "The inscription is worn beyond reading.");

        // ---- JEI (only shown when JEI is installed) ----
        add("jei.celestialascent.summon", "Boss Summoning");
        add("jei.celestialascent.trades.banker", "Banker Trades");
        add("jei.celestialascent.trades.titansmith", "Titansmith Trades");
        add("jei.celestialascent.trades.relic_dealer", "Relic Dealer Trades");
        add("jei.celestialascent.time", "Takes %s s");
        add("jei.celestialascent.needs_resonance", "Needs full resonance (%s)");
        add("jei.celestialascent.level", "Level %s");
        add("jei.celestialascent.health", "Health: %s");
        add("jei.celestialascent.drop_count", "Drops %s");
        add("jei.celestialascent.drop_looting", "Looting: up to +1 per level");
        add("jei.celestialascent.drop_each", "Every player at the fight gets their own loot");
        add("jei.celestialascent.minions", "Minions: %s");
        add("jei.celestialascent.exhaustion", "Exhaustion: 9%% of its health in 3 s or an ultimate → reels 2.5 s, +25%% damage");
        add("jei.celestialascent.where.shrine", "Use its Elemental Sigil on the altar in the middle of its shrine. Frost, Tide and Storm shrines are in the Overworld, the Magma shrine is in the Nether.");
        add("jei.celestialascent.where.end", "Defeat it in the End: every player within 200 blocks receives a Dragon Heart. Four End Crystals on the exit portal call it again.");
        add("jei.celestialascent.where.capital", "Guards the pylons of the Ruined Capital on the outer End islands, near a pylon not yet restored. Master Titansmiths sell maps to it.");
        add("jei.celestialascent.where.throne", "Use a Dragon Heart on the empty throne in the throne hall of the Ruined Capital.");
        add("jei.celestialascent.where.fallen_stars", "Offer 16 Stardust at its altar in a sanctum of the Fallen Stars.");
        add("jei.celestialascent.where.herald", "Offer 16 Stardust at its altar in the Fallen Stars, once you have defeated the Astral Seraph and the Nebula Leviathan.");
        add("jei.celestialascent.where.abyss", "Use the Abyssal Beacon below height 40 in the Abyss. The Abyss Citadel's throne floor, in a hall carved into the rock at about height 16, is made for the fight.");
        add("jei.celestialascent.info.coins", "Aster coins come in seven tiers, each worth ten of the tier below. Bankers exchange emeralds for coins, and bosses and Quest Boards pay in coins.\n\nPut a coin in the crafting grid to split it into ten of the tier below. To combine small coins, deposit them at a Bank Counter and withdraw bigger ones.");
        add("jei.celestialascent.info.dragon_heart", "When the Ender Dragon dies, every player within 200 blocks receives a Dragon Heart. Respawn the dragon with four End Crystals for more.\n\nYou need hearts for the Star Compass, to wake the Ender Colossus, and to evolve Ascendant armor and weapons to stage III and again to stage V.");
        add("jei.celestialascent.info.dormant_star_core", "Dropped by the Celestials of the Fallen Stars. Charge it in a Sky Altar in the Overworld, at night under open sky, to get a Star Core.");
        add("jei.celestialascent.info.shop_stall", "Your own shop: fill its stock and set a price and bundle size. Buyers pay with coins or their bank balance, and the money goes straight into your account, even while you are offline.\n\nEmpty stalls in trade cities can be rented for 100 coins: sneak and right-click.");
        add("jei.celestialascent.info.quest_board", "Offers three delivery quests each day. They pay coins and raise the village's prosperity. At each prosperity level the village builds something new by itself.");
        add("jei.celestialascent.info.bank_counter", "Keeps your coins in an account. Your balance works at every bank, survives death, and shops and pylons can take payment from it.\n\nA villager without a job next to it becomes a Banker.");
        add("jei.celestialascent.info.codex", "Every player receives the Celestial Codex when first joining. It always shows your next step on the ladder, with recipes.\n\nLost it? Craft a new one from a book and an amethyst shard.");
        add("jei.celestialascent.info.armor", "This armor evolves through five stages. Fight while wearing it: every monster you defeat adds a third of its health as resonance, a boss half of its health.\n\nWith full resonance (600 for stage II, 1,800 for III, 4,000 for IV, 8,000 for V) complete the evolution: stages II to IV at the set's station (IV with two splitters of one of the set's bosses), stage V at the Ascension Altar with a Spark of the First and a Trial Star. Each stage adds armor and toughness, from III also knockback resistance.");
        add("jei.celestialascent.info.celestial_crystal", "A floating, turning crystal that lights up its surroundings (light level 15). It crowns the Star Spire in trade cities.\n\nCrafted from 4 amethyst shards, a gold ingot and glowstone dust.");
    }

    // ---- per boss (the title card of its intro shows its epithet) ----

    private void frostTitan() {
        add("boss.celestialascent.frost_titan.epithet", "Lord of the Endless Winter");
        // Hints for the moves the player must answer (absolute_zero's is with the 1.x hints above).
        add("message.celestialascent.hint.frozen_grasp", "Sidestep its grasp!");
        add("message.celestialascent.hint.glacier_wall", "Ice walls rise: step off the lines!");
        add("message.celestialascent.hint.shatter", "Stay away from the ice!");
        add("message.celestialascent.hint.icicle_volley", "Icicle volley: get down!");
    }

    private void tideTitan() {
        add("boss.celestialascent.tide_titan.epithet", "Keeper of the Drowned Deep");
        add(Titans.BRINE_CRAWLER.get(), "Brine Crawler");
        add(Titans.TIDE_BUBBLE.get(), "Water Bubble");
        // Hints for the moves the player must answer (tsunami's is with the 1.x hints above).
        add("message.celestialascent.hint.riptide_lunge", "Sidestep its lunge!");
        add("message.celestialascent.hint.bubble_prison", "Hit the bubble to pop it!");
        add("message.celestialascent.hint.rising_tide", "The tide rises! Break its reef wall to drain it.");
        add("message.celestialascent.hint.undertow", "Undertow: run against the pull!");
        add("message.celestialascent.hint.trident_volley", "Trident volley: get down!");
        add("message.celestialascent.hint.tide_spout", "The tide drags you out of your cover!");
    }

    private void stormTitan() {
        add("boss.celestialascent.storm_titan.epithet", "Voice of the Thunderhead");
        add(Titans.STORM_WISP.get(), "Storm Wisp");
        // Hints for the moves the player must answer (tempest's is with the 1.x hints above).
        add("message.celestialascent.hint.storm_dash", "Sidestep its dash!");
        add("message.celestialascent.hint.chain_lightning", "Chain lightning: spread out! It leaps to anyone within 8 blocks.");
        add("message.celestialascent.hint.static_field", "Static field: stay out of the charged circles!");
        add("message.celestialascent.hint.eye_of_storm", "Eye of the storm: get into the calm eye, or out of the storm!");
        add("message.celestialascent.hint.sky_bolt", "Lightning seeks fliers: get down!");
        add("message.celestialascent.hint.storm_rods", "Lightning rods rise! Break them before they strike.");
    }

    private void magmaTitan() {
        add("boss.celestialascent.magma_titan.epithet", "Heart of the Molten Core");
        add(Titans.MAGMA_BROOD.get(), "Magma Brood");
        // Hints for the moves the player must answer (cataclysm's is with the 1.x hints above).
        add("message.celestialascent.hint.magma_fist", "Magma fist: cracks run on from its punch. Step off the line!");
        add("message.celestialascent.hint.obsidian_shell", "Obsidian shell: break it to stagger the titan!");
        add("message.celestialascent.hint.lava_geysers", "Lava geysers: step out of the circles!");
        add("message.celestialascent.hint.molten_rain", "Molten rain! Keep moving.");
        add("message.celestialascent.hint.fire_geyser", "Fire rises at fliers: get down!");
        add("message.celestialascent.hint.magma_cracks", "The ground cracks into magma: sneak across it or go round.");
        add("message.celestialascent.hint.lava_streams", "Lava streams flow! Stay out of them.");
    }

    private void sentinelConstruct() {
        add("boss.celestialascent.sentinel_construct.epithet", "Last Guard of the Empire");
        add(com.celestialascent.empire.Empire.SHIELD_DRONE.get(), "Shield Drone");
        add(com.celestialascent.empire.Empire.ALLIED_SENTINEL.get(), "Allied Sentinel");
        add(com.celestialascent.empire.Empire.AFTERIMAGE.get(), "Afterimage");
        // Hints for the moves the player must answer.
        add("message.celestialascent.hint.overload", "Jump the beam or take cover!");
        add("message.celestialascent.hint.sweep_laser", "Jump the beam or take cover!");
        add("message.celestialascent.hint.mortar_salvo", "Mortar shells: leave the circles!");
        add("message.celestialascent.hint.shield_drones", "Destroy the drones to break its shield!");
        add("message.celestialascent.hint.self_repair", "It is repairing itself: hit it hard to break the repair!");
        add("message.celestialascent.hint.tracking_laser", "Laser lock: get down!");
        add("message.celestialascent.hint.pylons", "The pylons zap anyone near them: break their end rods!");
    }

    private void enderColossus() {
        add("boss.celestialascent.ender_colossus.epithet", "Warden of the Shattered End");
        add(com.celestialascent.empire.Empire.RIFTLING.get(), "Riftling");
        add(com.celestialascent.empire.Empire.HEALING_CRYSTAL.get(), "Healing Crystal");
        // Hints for the moves the player must answer.
        add("message.celestialascent.hint.ender_beam", "Ender beam: leave the wedge or take cover!");
        add("message.celestialascent.hint.portal_ambush", "It steps out of a rift behind you: move!");
        add("message.celestialascent.hint.sky_inversion", "Gravity turns on you: get down!");
        add("message.celestialascent.hint.inversion", "Gravity turns over: get clear of it!");
        add("message.celestialascent.hint.healing_crystals", "Break the crystals before they heal it!");
        add("message.celestialascent.hint.gravity_well", "Fight its pull: get out of the inner circle!");
        add("message.celestialascent.hint.rift_storm", "Rift storm: shoot the bullets down or keep moving!");
    }

    private void astralSeraph() {
        add("boss.celestialascent.astral_seraph.epithet", "Choir of the Fallen Light");
        add("entity.celestialascent.crystal_warden", "Crystal Warden");
        // Hints for the moves the player must answer (crystal_choir's is with the 1.x hints above).
        add("message.celestialascent.hint.halo_disc", "Its halo comes back: step off the line!");
        add("message.celestialascent.hint.radiant_nova", "Jump over the ring of light!");
        add("message.celestialascent.hint.judgement_beam", "Keep moving: the beam follows you!");
        add("message.celestialascent.hint.crystal_pillars", "Break the crystals on the pillars: they shield it!");
    }

    private void nebulaLeviathan() {
        add("boss.celestialascent.nebula_leviathan.epithet", "Devourer Between the Stars");
        add("entity.celestialascent.starling", "Starling");
        // Hints for the moves the player must answer (devour's is with the 1.x hints above).
        add("message.celestialascent.hint.coil", "Leave the ring before it coils round you!");
        add("message.celestialascent.hint.tail_whip", "It turns its tail on you: run past its head!");
        add("message.celestialascent.hint.burrow_dive", "It comes up under you: leave the circle!");
        add("message.celestialascent.hint.gravity_tide", "The tide pulls and pushes: walk against it!");
        add("message.celestialascent.hint.island_edge", "The island's edge breaks away: stay off the rim!");
        add("message.celestialascent.hint.nebula_rifts", "Nebula rifts tear open in the floor: keep out of them!"); // B2b: the ring
    }

    private void sunHerald() {
        add("boss.celestialascent.sun_herald.epithet", "Herald of the Dying Sun");
        add("entity.celestialascent.ember_acolyte", "Ember Acolyte");
        add(com.celestialascent.stars.Stars.SUN_FIRE.get(), "Sun Fire");
        add("death.attack.celestialascent.sun_fire", "%1$s burned in the sun fire of %2$s");
        // Hints for the moves the player must answer.
        add("message.celestialascent.hint.dawn_blade", "Three sweeps of its staff: back away!");
        add("message.celestialascent.hint.corona_ring", "A ring of fire races out: jump over it!");
        add("message.celestialascent.hint.skyward_spears", "Sunspears rise at you: get down!");
        add("message.celestialascent.hint.eclipse", "Keep moving: the light strikes where you stood!");
        add("message.celestialascent.hint.sunspear_volley", "Step out of the warning lines!");
        add("message.celestialascent.hint.solar_wind", "The solar wind throws you back!");
        add("message.celestialascent.hint.supernova", "Find cover from the supernova!");
        add("message.celestialascent.hint.heliacal_rise", "Fire rains down, then it lands on you: keep moving!");
        add("message.celestialascent.hint.sun_fire", "Sun fire burns: stay out of it!");
    }

    private void voidSovereign() {
        add("boss.celestialascent.void_sovereign.epithet", "Sovereign of the Unmade");
        // Hints for the moves the player must answer.
        add("message.celestialascent.hint.void_meteors", "Meteors fall: leave the circles!");
        add("message.celestialascent.hint.black_hole", "Black hole: walk out of its pull!");
        add("message.celestialascent.hint.shadow_step", "It steps out of the shadows behind you: move!");
        add("message.celestialascent.hint.void_snare", "A chain of void reaches for you: get down!");
        add("message.celestialascent.hint.collapse", "The ground caves in: step off the cracks!");
        add("message.celestialascent.hint.void_chains", "Void chains: stay within 8 blocks of it!");
        add("message.celestialascent.hint.unmaking", "The Unmaking: leave each circle before it strikes!");
        add("message.celestialascent.hint.abyssal_throne", "The floor crumbles from the edge: get close to it!");
    }

    /** B3a: the First Ascendant: his name, stages and lines, his items, his summon, the bound sky, his fight's hints. */
    private void firstAscendant() {
        add("entity.celestialascent.first_ascendant", "First Ascendant");
        add("boss.celestialascent.first_ascendant.the", "The First Ascendant");
        add("boss.celestialascent.first_ascendant.epithet", "Fallen Crown of the Four Realms");
        add("boss.celestialascent.first_ascendant.stage2", "Realm of the Ender");
        add("boss.celestialascent.first_ascendant.stage3", "Realm of the Stars");
        add("boss.celestialascent.first_ascendant.stage4", "Realm of the Void");
        add("boss.celestialascent.first_ascendant.stage5", "Ascended");
        // his lines under the scene card (SceneLines): the intro, the changes into Ender, Stars and Void, his break, his death
        // "the" and "last." kept together (a no-break space): "last." never stands alone on its row of the card
        add("boss.celestialascent.first_ascendant.line.1", "Another who would ascend. I was the first. I will be the\u00A0last.");
        add("boss.celestialascent.first_ascendant.line.2", "An empire knelt before me. So will you.");
        add("boss.celestialascent.first_ascendant.line.3", "I tore the stars from the sky. Watch them fall for me.");
        add("boss.celestialascent.first_ascendant.line.4", "The void did not swallow me. I swallowed it.");
        add("boss.celestialascent.first_ascendant.line.5", "Enough! Behold what ascension truly means!");
        add("boss.celestialascent.first_ascendant.line.6", "The crown... is heavy. Bear it better than I did.");
        add("item.celestialascent.zenith_sigil", "Zenith Sigil");
        add("item.celestialascent.spark_of_the_first", "Spark of the First");
        add("tooltip.celestialascent.spark_of_the_first", "With a Trial Star it takes a piece of gear to stage V at the Ascension Altar");
        add("jei.celestialascent.info.spark_of_the_first", "Dropped by the First Ascendant for everyone who fought him.\n\nWith one Trial Star and the set's material it takes a piece of gear to stage V at the Ascension Altar: a Colossus Core (Imperial), a Star Core (Stellar), a Primordial Core (Void), a Dragon Heart (Ascendant), two cores of the piece's element (Titan; for the titan multitool, any two).");
        add("constellation.celestialascent.crown", "The Crown");
        add("jei.celestialascent.where.zenith", "Use a Zenith Sigil on the Ascension Altar once you have beaten the Void Sovereign: the ascent leads up to the Zenith's throne.");
        add("message.celestialascent.zenith.sky_bound", "The First Ascendant binds the sky.");
        add("message.celestialascent.zenith.sky_free", "The sky is free");
        add("message.celestialascent.zenith.edge", "The Zenith ends here");
        add("entity.celestialascent.realm_seal", "Realm Seal");
        add("message.celestialascent.hint.seals", "Break the seals!");
        add("message.celestialascent.hint.riposte_stance", "His blade is raised: hold back, every blow is answered!");
        add("message.celestialascent.hint.blade_frost", "His blade turns to frost: its hits slow!");
        add("message.celestialascent.hint.blade_tide", "His blade turns to tide: its hits throw you back!");
        add("message.celestialascent.hint.blade_storm", "His blade turns to storm: spread out, its hits jump!");
        add("message.celestialascent.hint.blade_magma", "His blade turns to magma: its hits leave burning ground!");
        add("message.celestialascent.hint.ender_pylons", "Pylons rise: hide behind the pillars, break both end rods to silence one!");
        add("message.celestialascent.hint.ender_marked", "Marked spots sweep beams across the platform: step out of their lines!");
        add("message.celestialascent.hint.stars_constellation", "He draws constellations: stand in the gaps between the lines!");
        add("message.celestialascent.hint.void_holes", "The outer ring cracks: void holes open where the floor is marked!");
        add("message.celestialascent.hint.void_marked", "The void bursts where the floor is marked: step out of the marked squares!");
        add("message.celestialascent.hint.void_grasp", "He pulls you in: sprint against the pull!");
        add("message.celestialascent.hint.void_shadow", "Each blow leaves a shadow that strikes again: dodge twice!");
        add("message.celestialascent.hint.ascended", "Take to the sky, or leap between the islands!");
    }

    // ---- B1: boss difficulty (the chat line when a boss adapts to the players' gear) ----

    private void difficulty() {
        add("message.celestialascent.boss_adapts", "%s adapts to your gear: health ×%s, damage ×%s");
        // A multiplier's whole and tenth, two ints (ScalingNotice.decimal), so each reader sees their own decimal mark.
        // Minecraft reads %1$d as %1$s when it loads a language file.
        add("message.celestialascent.decimal", "%1$d.%2$d");
        // Two decimals as three ints (the whole, the tenth, the hundredth; WeaponTooltip.num): a %02d would lose its
        // padding when Minecraft loads the file.
        add("message.celestialascent.decimal2", "%1$d.%2$d%3$d");
        add("boss.celestialascent.frost_titan.the", "The Frost Titan");
        add("boss.celestialascent.tide_titan.the", "The Tide Titan");
        add("boss.celestialascent.storm_titan.the", "The Storm Titan");
        add("boss.celestialascent.magma_titan.the", "The Magma Titan");
        add("boss.celestialascent.sentinel_construct.the", "The Sentinel Construct");
        add("boss.celestialascent.ender_colossus.the", "The Ender Colossus");
        add("boss.celestialascent.astral_seraph.the", "The Astral Seraph");
        add("boss.celestialascent.nebula_leviathan.the", "The Nebula Leviathan");
        add("boss.celestialascent.sun_herald.the", "The Sun Herald");
        add("boss.celestialascent.void_sovereign.the", "The Void Sovereign");
    }

    // ---- B2a: Ascension tiers ----

    private void ascension() {
        add("ascension.celestialascent.tier.2", "Empowered");
        add("ascension.celestialascent.tier.3", "Unbound");
        add("ascension.celestialascent.tier.4", "Besieging");
        add("ascension.celestialascent.tier.5", "Relentless");
        add("ascension.celestialascent.tier_line", "Tier %s · %s");
        add("ascension.celestialascent.tier_plain", "Tier %s");
        add("ascension.celestialascent.cost.none", "no extra cost");
        add("ascension.celestialascent.cost.seal", "1 seal");
        add("ascension.celestialascent.cost.seals", "%s seals");
        add("ascension.celestialascent.cost.splitter", "1 splitter");
        add("ascension.celestialascent.cost.splitters", "%s splitters");
        // /celestialascent boss info: the tier that acts ("Tier IV · Besieging"), and the boss's own while tiers are off
        add("message.celestialascent.boss_info_tier", "ascension: %s");
        add("message.celestialascent.boss_info_tier_off", "ascension: %s (set: %s, but ascension.enabled is off)");
        add("item.celestialascent.ascension_seal", "Ascension Seal");
        add("item.celestialascent.ascension_splitter", "Ascension Splitter");
        add("item.celestialascent.ascension_splitter.boss", "Ascension Splitter (%s)");
        add("block.celestialascent.ascension_trophy", "Ascension Trophy");
        add("block.celestialascent.ascension_trophy.named", "%s Trophy (%s)");
        // a win raised the tier a player may select: "Frost Titan: Tier II · Empowered unlocked"
        add("ascension.celestialascent.unlocked", "%s: %s unlocked");
        // the action bar at a summoning block: sneak + right-click shows "Tier III · Unbound: 1 seal, 1 splitter"; a refusal
        // names only what is missing: "Tier IV · Besieging – missing: 2 splitters"
        add("ascension.celestialascent.selected", "%s: %s");
        add("ascension.celestialascent.first_kill", "Tier II opens with the first kill");
        add("ascension.celestialascent.off", "Ascension tiers are off on this server");
        add("ascension.celestialascent.missing", "%s – missing: %s");
        // the action bar when a paid summon starts: "Tier III · Unbound paid: 1 seal, 1 splitter"
        add("ascension.celestialascent.paid", "%s paid: %s");
        add("item.celestialascent.abyssal_beacon.tier", "Summons at %s");
        // JEI (spec §4, Texts): the "Ascension Tiers" category (a page per tier II to V) and the info pages, worded as the
        // Codex chapter ascension_tiers where both say the same (GuideTests.ascensionJeiTexts)
        add("jei.celestialascent.ascension", "Ascension Tiers");
        add("jei.celestialascent.ascension.stats", "%s%% health, %s%% damage");
        add("jei.celestialascent.ascension.defaults", "Default values; a server's config may change them");
        add("jei.celestialascent.ascension.moves", "The attacks and combos of its next stage, one stage early, except heals and shields");
        add("jei.celestialascent.ascension.adds", "Up to 50%% more minions and adds at once; its hazards and lingering zones last 50%% longer");
        add("jei.celestialascent.ascension.rage", "Below 25%% health, a rage for the rest of the fight: 20%% less time between its attacks");
        add("jei.celestialascent.ascension.cost", "Paid on top of the usual offering");
        add("jei.celestialascent.ascension.each_win", "Each win, for everyone who gets their own loot");
        add("jei.celestialascent.ascension.first_win", "Your first win at this tier with your own loot");
        add("jei.celestialascent.info.ascension_seal", "Pays for boss summons at Ascension tier II or higher: one seal per summon, on top of the usual offering. A seal is made from any boss core (the four titan cores, the Colossus Core, a Dormant Star Core or the Void Heart) and 4 gold ingots.\n\nSneak and right-click a boss's summoning block, with an empty hand or anything that isn't a block, to cycle through the tiers you have unlocked there; your action bar shows each tier and its cost. Then summon as usual, and your action bar confirms the tier and what it cost. The Void Sovereign has no summoning block: sneak and use the Abyssal Beacon to cycle its tier. The beacon keeps the tier and shows it in its tooltip.\n\nA boss's tiers open with its first kill: then tier II is yours, and each win at the highest tier open to you opens the next.");
        add("jei.celestialascent.info.ascension_splitter", "Won at Ascension tier II or higher by everyone who gets their own loot: one fewer than the tier each win (1 to 4). Tier III costs 1 splitter of that boss, IV 2, V 3, on top of a seal.\n\nEach boss has its own splitter, in its colour.\n\nTwo splitters of one boss take a piece of that boss's set to stage IV at the set's station: a titan's for Titan gear of its element (for the titan multitool: any titan's), the Sentinel Construct's or the Ender Colossus's for Imperial gear, a Celestial's for Stellar gear, the Void Sovereign's for Void gear, the First Ascendant's for Ascendant gear.");
        add("tooltip.celestialascent.ascension_splitter.tiers", "Ascension tiers III to V cost splitters of their boss");
        add("tooltip.celestialascent.ascension_splitter", "Two of the same boss take a piece of that boss's set to stage IV");
        add("jei.celestialascent.info.ascension_trophy", "Your first win at each Ascension tier from II on with your own loot brings a trophy: the boss in miniature on a plinth, framed in bronze for tier II, silver for III, gold for IV and starlight for V. It keeps its boss and tier when you break it.");
    }

    /** B2b: the Trial (boss rush). */
    private void trial() {
        add("trial.celestialascent.rush.titans", "Titans");
        add("trial.celestialascent.rush.empire_abyss", "Empire & Abyss");
        add("trial.celestialascent.rush.stars", "Stars");
        add("trial.celestialascent.rush.great", "Great Rush");
        add("trial.celestialascent.rush.titans.condition", "Defeat all four Elemental Titans once.");
        add("trial.celestialascent.rush.empire_abyss.condition", "Defeat the Sentinel Construct, the Ender Colossus and the Void Sovereign once.");
        add("trial.celestialascent.rush.stars.condition", "Defeat the Astral Seraph, the Nebula Leviathan and the Sun Herald once.");
        add("trial.celestialascent.rush.great.condition", "Win the other three rushes and defeat the First Ascendant.");
        add("trial.celestialascent.cost.seal", "1 Ascension Seal");
        add("trial.celestialascent.cost.seals", "%s Ascension Seals");
        add("trial.celestialascent.cost.boss_splitter", "1 %s splitter");
        add("trial.celestialascent.cost.boss_splitters", "%s %s splitters");
        add("trial.celestialascent.delivered", "What the Trial, a summoning or a station owed you is back with you: a refund after a server stop, rewards that did not fit, or the splitters of an upgraded piece.");
        add("block.celestialascent.trial_stone", "Trial Stone");
        add("block.celestialascent.trial_bricks", "Trial Bricks");
        add("block.celestialascent.trial_lamp", "Trial Lamp");
        add("block.celestialascent.return_beacon", "Return Beacon");
        add("block.celestialascent.trial_altar", "Trial Altar");
        add("item.celestialascent.trial_star", "Trial Star");
        add("trial.celestialascent.refuse.off", "The Trial is off on this server.");
        add("trial.celestialascent.refuse.dimension", "This server has no Trial dimension.");
        add("trial.celestialascent.refuse.away", "You are not at this altar: start the Trial from beside it.");
        add("trial.celestialascent.refuse.running", "A Trial is already running at this altar.");
        add("trial.celestialascent.refuse.in_run", "You are already in a Trial.");
        add("trial.celestialascent.refuse.locked", "%s is locked: %s");
        add("trial.celestialascent.refuse.tier", "You have not unlocked %s for this rush.");
        add("trial.celestialascent.refuse.missing", "Missing: %s");
        add("trial.celestialascent.refuse.full", "Every arena of the Trial is in use.");
        add("trial.celestialascent.refuse.arena", "The Trial's arena could not be built.");
        add("trial.celestialascent.refuse.dead_or_spectating", "You cannot start the Trial while dead or spectating.");
        add("trial.celestialascent.refuse.left_out", "Only those who defeated the First Ascendant may face him in the Great Rush.");
        add("trial.celestialascent.time", "%s:%s.%s");
        add("trial.celestialascent.bar.first", "First: %s · %s s");
        add("trial.celestialascent.bar.zenith", "The Zenith: %s · %s s");
        add("trial.celestialascent.bar.next", "Next: %s · %s s");
        add("trial.celestialascent.bar.return", "Return in %s s");
        add("trial.celestialascent.won", "Trial won: %s at %s in %s.");
        add("trial.celestialascent.failed", "The Trial failed (%s): nobody is left in the arena, and its costs are spent.");
        add("trial.celestialascent.returned", "You were brought back from the Trial to its altar.");
        add("trial.celestialascent.returned_spawn", "You were brought back from the Trial to your respawn point: its altar could not be reached.");
        add("trial.celestialascent.beacon.confirm", "Use the beacon again to give up the Trial.");
        add("trial.celestialascent.beacon.left", "You left the Trial.");
        add("trial.celestialascent.aborted", "The Trial (%s) was called off: it could not go on.");
        add("trial.celestialascent.left_arena", "You left the arena: you are out of the Trial.");
        add("trial.celestialascent.move_failed", "The way into the Zenith failed; you are back at the altar.");
        add("block.celestialascent.rush_trophy", "Rush Trophy");
        add("block.celestialascent.rush_trophy.named", "%s · %s");
        add("trial.celestialascent.rush.titans.trophy", "Titans Rush Trophy");
        add("trial.celestialascent.rush.empire_abyss.trophy", "Empire & Abyss Rush Trophy");
        add("trial.celestialascent.rush.stars.trophy", "Stars Rush Trophy");
        add("trial.celestialascent.rush.great.trophy", "Great Rush Trophy");
        add("trial.celestialascent.record", "A new best time on this server: place %s of %s.");
        add("container.celestialascent.trial_altar", "Trial Altar");
        add("trial.celestialascent.menu.start", "Start the Trial");
        add("trial.celestialascent.menu.off", "The Trial is off on this server.");
        add("trial.celestialascent.menu.running", "A Trial is running at this altar.");
        add("trial.celestialascent.menu.cost", "Cost: %s");
        add("trial.celestialascent.menu.first", "First win at this tier: %s, %s");
        add("trial.celestialascent.menu.first_done", "First win at this tier: already yours");
        add("trial.celestialascent.menu.each", "Each win: %s");
        add("trial.celestialascent.menu.each_splitter", "1 splitter of each boss");
        add("trial.celestialascent.menu.each_splitters", "%s splitters of each boss");
        add("trial.celestialascent.menu.best", "Best times (%s)");
        add("trial.celestialascent.menu.best_none", "No time yet.");
        add("trial.celestialascent.menu.best_line", "%s. %s  %s");
        add("jei.celestialascent.info.trial_star", "A rare material: one comes with your first win of each rush at each tier of the Trial. With a Spark of the First and the set's material it takes a piece of gear to stage V at the Ascension Altar.");
        add("tooltip.celestialascent.trial_star", "With a Spark of the First it takes a piece of gear to stage V at the Ascension Altar");
        add("jei.celestialascent.info.rush_trophy", "Given for your first win of a rush at a tier of the Trial: the rush's emblem on a plinth, framed in starstone for tier I, bronze for II, silver for III, gold for IV and starlight for V. It keeps its rush and tier when you break it.");
        add("jei.celestialascent.info.trial_altar", "Right-click it to start a rush of the Trial: choose a rush you have unlocked and a tier, and everyone within 8 blocks goes along. The player who starts pays 1 Ascension Seal per boss, and from tier III on also the splitters of each boss that a single summon at that tier costs.");
    }

    /** B3a: the Zenith (the First Ascendant's ascent): its run's lines, its start's refusals, its blocks, its fall, the sigil's page. */
    private void zenith() {
        add("zenith.celestialascent.failed", "The ascent failed (%s): nobody is left on the Zenith, and its costs are spent.");
        add("zenith.celestialascent.aborted", "The ascent (%s) was called off: it could not go on.");
        add("zenith.celestialascent.left_arena", "You left the Zenith's throne: you are out of the ascent.");
        add("zenith.celestialascent.beacon.confirm", "Use the beacon again to give up the ascent.");
        add("zenith.celestialascent.beacon.left", "You left the ascent.");
        add("zenith.celestialascent.bar.arrival", "%s · %s s");
        add("zenith.celestialascent.return", "Return in %s s");
        // The start's refusals: TrialStart's shared checks under the Zenith's prefix, then its own terms. The
        // switch (refuse.off) never refuses an ascent (decision D6), but every shared key has its text.
        add("zenith.celestialascent.refuse.off", "The ascent is off on this server.");
        add("zenith.celestialascent.refuse.dead_or_spectating", "You cannot ascend while dead or spectating.");
        add("zenith.celestialascent.refuse.dimension", "This server has no Zenith dimension.");
        add("zenith.celestialascent.refuse.away", "You are not at this altar: ascend from beside it.");
        add("zenith.celestialascent.refuse.running", "An ascent is already under way from this altar.");
        add("zenith.celestialascent.refuse.in_run", "You are already in a Trial or an ascent.");
        add("zenith.celestialascent.refuse.full", "Every throne of the Zenith is in use.");
        add("zenith.celestialascent.refuse.arena", "The Zenith's throne could not be built.");
        add("zenith.celestialascent.refuse.not_worthy", "Only those who defeated the Void Sovereign may ascend.");
        add("zenith.celestialascent.refuse.left_out", "Only those who defeated the Void Sovereign may ascend.");
        add("zenith.celestialascent.refuse.tier", "%s is not unlocked for the First Ascendant yet.");
        add("zenith.celestialascent.refuse.sigil", "You need a Zenith Sigil to ascend.");
        add("zenith.celestialascent.refuse.missing", "%s – missing: %s");
        add("block.celestialascent.zenith_stone", "Zenith Stone");
        add("block.celestialascent.zenith_seam_stone", "Zenith Seam Stone");
        add("block.celestialascent.zenith_bricks", "Zenith Bricks");
        add("block.celestialascent.zenith_lamp", "Zenith Lamp");
        add("death.attack.celestialascent.zenith_fall", "%1$s fell from the Zenith");
        add("jei.celestialascent.info.zenith_sigil", "Opens the way to the Zenith. Use it on the Ascension Altar once you have beaten the Void Sovereign: you and everyone within 8 blocks who has beaten it too ascend to a throne of your own to face the First Ascendant.\n\nEach ascent takes one sigil; from tier II on, the tier's cost is paid as well, as for any summon. A lost fight spends it; an ascent called off by a server stop or crash gives it back.\n\nMade from Titan Shards, Stardust, Void Essence, Imperial Plating and a gold ingot.");
    }
}

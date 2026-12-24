package com.celestialascent.ruins.site;

import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.empire.ThroneBlock;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinLoot;
import com.celestialascent.titans.Titans;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.celestialascent.ruins.RuinLoot.item;
import static com.celestialascent.ruins.RuinLoot.registered;

/**
 * The ruined capital (R-2b; tools/ruins/capital.py): the outer End's city quarter round the Pylon of the Throne, with the
 * throne hall north of it. Two arenas, both on the core: the Sentinel Construct's plaza round the Pylon of the Throne
 * (the main arena: the core's middle), and the Ender Colossus's throne hall round the Empty Throne.
 */
public final class CapitalSite implements RuinSite {
    public static final CapitalSite SITE = new CapitalSite();

    private CapitalSite() {}

    @Override
    public String key() {
        return "capital";
    }

    @Override
    public String structure() {
        return "ruined_capital";
    }

    /**
     * The vault: the End's building blocks, food and pearls for the islands, progression a tier below the Colossus's own
     * drops (titan shards, gold and silver coins, never Imperial Plating, Ender Gears or its coins), and now and then the
     * Dragon Heart that wakes it (the Ender Dragon's drop and a relic dealer's trade).
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("capital",
                List.of(item(Items.PURPUR_BLOCK, 12, 4, 12), item(Items.END_STONE_BRICKS, 10, 6, 16), item(Items.PURPUR_PILLAR, 6, 2, 6),
                        item(Items.END_ROD, 6, 1, 4), item(Items.MAGENTA_STAINED_GLASS, 5, 2, 6), item(Items.OBSIDIAN, 5, 2, 6),
                        item(Items.CRYING_OBSIDIAN, 3, 1, 3)), 2, 3,
                List.of(item(Items.CHORUS_FRUIT, 10, 3, 8), item(Items.GOLDEN_CARROT, 6, 2, 5), item(Items.ENDER_PEARL, 8, 1, 3),
                        item(Items.EXPERIENCE_BOTTLE, 6, 1, 4), item(Items.FIREWORK_ROCKET, 6, 3, 8), item(Items.GOLDEN_APPLE, 3, 1, 1),
                        item(Items.PHANTOM_MEMBRANE, 3, 1, 2)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.GOLD_INGOT, 10, 2, 6), item(Items.EMERALD, 8, 2, 5), item(Items.NETHERITE_SCRAP, 3, 1, 1),
                        item(Items.SHULKER_SHELL, 3, 1, 2), registered(Titans.TITAN_SHARD, 6, 1, 3),
                        registered(Economy.COINS.get(CoinTier.GOLD), 10, 1, 3), registered(Economy.COINS.get(CoinTier.SILVER), 8, 3, 9)), 1, 2,
                Empire.DRAGON_HEART, 0.03f, 0.25f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("ruined_capital", "The Ruined Capital", "Die verfallene Hauptstadt",
                "An unread inscription. It waits somewhere beneath the ruined capital of the Ender Empire.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo unter der verfallenen Hauptstadt des Enderimperiums.");
        LoreEntries.entry("ruined_capital", "sigil", "The Empty Throne", "Der leere Thron",
                "The throne has stood empty since the last emperor fell, but it is not unguarded. Restore the Pylon of the Throne, and the barrier before the hall will fade. Then lay a %s upon the throne. The heart remembers the sky it was torn from, and what sleeps beneath the throne will answer it.",
                "Der Thron steht leer, seit der letzte Kaiser fiel, doch unbewacht ist er nicht. Stell den Pylon des Throns wieder her, und die Barriere vor der Halle verblasst. Dann lege ein %s auf den Thron. Das Herz erinnert sich an den Himmel, aus dem es gerissen wurde, und was unter dem Thron schläft, wird ihm antworten.",
                new ItemArg(Empire.DRAGON_HEART));
        LoreEntries.entry("ruined_capital", "pylons", "The Three Pylons", "Die drei Pylonen",
                "Three pylons held the city: Craft fed the forges, Trade called the merchants in from the outer isles, and the Throne kept the hall sealed. When the Empire fell, its Constructs stayed at their posts. They wake whenever someone comes near a broken pylon, and no pylon can be mended while one of them still stands guard.",
                "Drei Pylonen trugen die Stadt: die Schmiede nährte die Essen, der Handel rief die Kaufleute von den äußeren Inseln herbei, und der Thron hielt die Halle versiegelt. Als das Imperium fiel, blieben seine Konstrukte auf ihren Posten. Sie erwachen, sobald sich jemand einem zerbrochenen Pylon nähert, und kein Pylon lässt sich heilen, solange noch einer von ihnen Wache hält.");
        LoreEntries.entry("ruined_capital", "colossus", "The Last War Machine", "Die letzte Kriegsmaschine",
                "The Colossus does not walk to you. It steps through the void and stands behind you before you can turn. Wounded, it raises pillars of end stone and sets crystals on them that knit its body whole again: break them first. Keep to solid stone. When it seizes you, it hurls you back toward the throne.",
                "Der Koloss kommt nicht zu dir. Er tritt durch die Leere und steht hinter dir, bevor du dich umdrehen kannst. Verwundet lässt er Säulen aus Endstein wachsen und setzt Kristalle darauf, die seinen Körper wieder zusammenfügen: Zerbrich sie zuerst. Bleib auf festem Stein. Wenn er dich packt, schleudert er dich zurück zum Thron.");
        LoreEntries.entry("ruined_capital", "fall", "The Fall of the Capital", "Der Fall der Hauptstadt",
                "We built our city on islands that drift through nothing, and we called the void our moat. Then the dragon came. It tore the bridges from the islands and the towers from the streets, and the emperor went down into the vault with the last of his guard. None of them came back up.",
                "Wir bauten unsere Stadt auf Inseln, die durch das Nichts treiben, und nannten die Leere unseren Graben. Dann kam der Drache. Er riss die Brücken von den Inseln und die Türme von den Straßen, und der Kaiser stieg mit den Letzten seiner Garde in das Gewölbe hinab. Keiner von ihnen kam wieder herauf.");
        LoreEntries.entry("ruined_capital", "emperor", "The Emperor's Decree", "Der Erlass des Kaisers",
                "By order of the throne: the Colossus shall sleep until the dragon's heart is laid before it. It knows no master but the one who wakes it, and it fights for no one. Whoever reads this: do not wake it to rule. Wake it only to end it.",
                "Auf Befehl des Throns: Der Koloss schläft, bis man ihm das Herz des Drachen vorlegt. Er kennt keinen Herrn außer dem, der ihn weckt, und er kämpft für niemanden. Wer immer dies liest: Weck ihn nicht, um zu herrschen. Weck ihn nur, um ihm ein Ende zu machen.");
    }

    /**
     * The Sentinel's plaza round the Pylon of the Throne (the main arena; the pylon on its dais, 2 over the floor): its
     * pylons rise 9 out round it, the ring reaches 15.5.
     */
    public static final RuinArena PLAZA = new RuinArena("plaza", null, pylon(PylonBlock.Kind.THRONE), 11.5, 15.5, 2, 14);

    /**
     * The Ender Colossus's throne hall round the Empty Throne: interior 31 x 31, open to the sky, the throne on its dais;
     * its crystal pillars rise 10 out round the Colossus, the ring reaches 14.5 (10 + 4).
     */
    public static final RuinArena THRONE_HALL = new RuinArena("throne hall", null, s -> s.getBlock() instanceof ThroneBlock, 13.5, 14.5, 2, 14);

    /** The Pylons of Craft and Trade on their raised plazas: their Sentinels' pylons need the ring to 11.5 clear. */
    public static final RuinArena CRAFT_PLAZA = new RuinArena("craft plaza", null, pylon(PylonBlock.Kind.CRAFT), 4.5, 11.5, 2, 14);
    public static final RuinArena TRADE_PLAZA = new RuinArena("trade plaza", null, pylon(PylonBlock.Kind.TRADE), 4.5, 11.5, 2, 14);

    private static java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> pylon(PylonBlock.Kind kind) {
        return s -> s.getBlock() instanceof PylonBlock && s.getValue(PylonBlock.KIND) == kind;
    }

    @Override
    public List<RuinArena> arenas() {
        return List.of(PLAZA, THRONE_HALL, CRAFT_PLAZA, TRADE_PLAZA);
    }

    /**
     * Capitals found from these End origins in the dev world (seed 1448277976; /celestialascent ruins find; the fix
     * round's rules: the hall's solid zone, min_solid 0.95): core_a at (4636, 63, -3508), core_c at (2032, 62, 2808),
     * core_c at (-6666, 65, 2008), the Pylon of the Throne's spot. The pieces: a broken bridge, the vault's antechamber
     * and rooms, its spiral stair; no surface hall (the treasury is part of the core) and no approach path (the avenues
     * are the core's). The boss checks: the Sentinel Construct on the plaza (its pylons), the Ender Colossus in the throne
     * hall (its crystal pillars).
     */
    @Override
    public Tour tour() {
        return new Tour("minecraft:the_end", new int[][]{{5000, -3000}, {3000, 3000}, {-6000, 2000}},
                new TourPieces("bridge_", null, "vault_ante", "vault_hoard|vault_archive|vault_armory", null, null, "vault_stairs"),
                new BossCheck("celestialascent:sentinel_construct", 0.6f, "mortar_salvo"),
                List.of(new BossCheck("celestialascent:ender_colossus", 0.6f, "void_slam", 1)));
    }
}

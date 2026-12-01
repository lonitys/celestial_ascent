package com.celestialascent.ruins.site;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.empire.Empire;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.guide.LoreEntries;
import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinLoot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static com.celestialascent.ruins.RuinLoot.item;
import static com.celestialascent.ruins.RuinLoot.registered;

/**
 * The Abyss citadel (R-2b; tools/ruins/citadel.py): a cave hall the citadel carves itself at fixed_y 16 in the Abyss, its
 * throne floor the Void Sovereign's recommended arena (the Sovereign keeps its "summon anywhere in the Abyss" rule: its
 * beacon works below height 40). The arena is measured from the anchor stone (a lodestone) on the dais in the middle.
 */
public final class CitadelSite implements RuinSite {
    public static final CitadelSite SITE = new CitadelSite();

    private CitadelSite() {}

    @Override
    public String key() {
        return "citadel";
    }

    @Override
    public String structure() {
        return "abyss_citadel";
    }

    /**
     * The vault: the citadel's dark stone and crystals, food and pearls for the depths, progression a tier below the
     * Sovereign's (diamonds, netherite scrap, a little stardust from the Fallen Stars, the Empire's plating, gears and coins;
     * never Void Essence, its heart or its coins), and now and then the Abyssal Beacon that calls it.
     */
    @Override
    public RuinLoot.Vault vault() {
        return new RuinLoot.Vault("citadel",
                List.of(item(Items.OBSIDIAN, 10, 3, 8), item(Items.CRYING_OBSIDIAN, 6, 1, 4), item(Items.POLISHED_BLACKSTONE_BRICKS, 10, 6, 16),
                        item(Items.BLACKSTONE, 6, 4, 12), item(Items.AMETHYST_SHARD, 6, 2, 6), item(Items.SOUL_LANTERN, 5, 1, 3),
                        item(Items.DEEPSLATE_TILES, 6, 4, 12)), 2, 3,
                List.of(item(Items.GOLDEN_APPLE, 5, 1, 2), item(Items.GOLDEN_CARROT, 8, 2, 5), item(Items.EXPERIENCE_BOTTLE, 8, 2, 5),
                        item(Items.ENDER_PEARL, 6, 1, 3), registered(Abyss.ASCENSION_PEARL, 4, 1, 1), item(Items.COOKED_BEEF, 6, 2, 5)), 1, 3,
                List.of(item(Items.DIAMOND, 10, 1, 3), item(Items.NETHERITE_SCRAP, 6, 1, 2), item(Items.ECHO_SHARD, 3, 1, 2),
                        registered(com.celestialascent.stars.Stars.STARDUST, 5, 1, 3),
                        registered(Economy.COINS.get(CoinTier.ENDER), 8, 1, 2), registered(Empire.IMPERIAL_PLATING, 3, 1, 2),
                        registered(Empire.ENDER_GEAR, 4, 1, 3), registered(Economy.COINS.get(CoinTier.GOLD), 6, 1, 3)), 1, 2,
                Abyss.ABYSSAL_BEACON, 0.03f, 0.3f);
    }

    @Override
    public void lore() {
        LoreEntries.ruin("abyss_citadel", "The Abyss Citadel", "Die Abgrundzitadelle",
                "An unread inscription. It waits somewhere in the citadel of the Abyss.",
                "Eine ungelesene Inschrift. Sie wartet irgendwo in der Zitadelle des Abgrunds.");
        LoreEntries.entry("abyss_citadel", "sigil", "The Beacon", "Das Leuchtfeuer",
                "The Sovereign answers no altar. Kindle an %s anywhere in the Abyss, deeper than the height of forty, and it will come to you wherever you stand. We built this floor so that it would come here: wide, solid, and far from any edge. Stand on the throne floor when you call it.",
                "Der Herrscher antwortet keinem Altar. Entzünde ein %s irgendwo im Abgrund, tiefer als die Höhe vierzig, und er kommt zu dir, wo immer du stehst. Wir haben diesen Boden gebaut, damit er hierher kommt: weit, fest und fern jeder Kante. Steh auf dem Thronboden, wenn du ihn rufst.",
                new ItemArg(Abyss.ABYSSAL_BEACON));
        LoreEntries.entry("abyss_citadel", "throne", "The Abyssal Throne", "Der Abgrundthron",
                "When its end is near, it sits upon a throne that is not there, and the floor forgets you. Ring after ring falls away from the edge toward its feet, and comes back only when it rises again. Stay close to it: the ground nearest the Sovereign is the last to go.",
                "Wenn sein Ende nah ist, setzt er sich auf einen Thron, den es nicht gibt, und der Boden vergisst dich. Ring um Ring bricht vom Rand her bis zu seinen Füßen weg und kehrt erst zurück, wenn er sich wieder erhebt. Bleib nah bei ihm: Der Boden neben dem Herrscher vergeht als letzter.");
        LoreEntries.entry("abyss_citadel", "collapse", "Where It Looks", "Wohin er blickt",
                "The ground gives way where it looks: never stand still under its gaze. It chains those who run, and the chain bites once they stray more than eight paces. It steps out of the shadow behind whoever turns their back. Its wraiths serve it alone; strike them down, and they will not return until it calls again.",
                "Der Boden gibt nach, wohin er blickt: Bleib unter seinem Blick niemals stehen. Wer flieht, den legt er in Ketten, und die Kette beißt, sobald er sich mehr als acht Schritte entfernt. Hinter jedem, der ihm den Rücken kehrt, tritt er aus dem Schatten. Seine Geister dienen nur ihm; schlag sie nieder, und sie kehren erst zurück, wenn er wieder ruft.");
        LoreEntries.entry("abyss_citadel", "wardens", "The Wardens", "Die Wächter",
                "We came down to bind it. We carved this hall into the deep stone, raised the braziers and lit them with crystals that drink the dark, and for a time the Sovereign slept beneath our feet. Then the stone began to crack under the wardens who stood their watch too long.",
                "Wir stiegen hinab, um ihn zu binden. Wir schlugen diese Halle in den tiefen Stein, errichteten die Feuerbecken und entzündeten sie mit Kristallen, die die Dunkelheit trinken, und eine Zeit lang schlief der Herrscher unter unseren Füßen. Dann begann der Stein unter den Wächtern zu reißen, die zu lange auf ihrem Posten standen.");
        LoreEntries.entry("abyss_citadel", "chains", "The Broken Chains", "Die zerrissenen Ketten",
                "The chains held for a hundred years and broke in a single night. The cage is empty and the wardens are dust; only their wraiths still keep watch in the halls. They do not serve the Sovereign. They serve nothing now but the dark they were bound to.",
                "Die Ketten hielten hundert Jahre und rissen in einer einzigen Nacht. Der Käfig ist leer, und die Wächter sind Staub; nur ihre Geister halten noch Wache in den Hallen. Sie dienen nicht dem Herrscher. Sie dienen nur noch der Dunkelheit, an die sie gebunden wurden.");
    }

    /**
     * The throne floor round its anchor (a lodestone inlaid in the dais, which lies flush in the floor; the arena is measured
     * from the hidden light of level 13 over it, 1 over the floor: nothing the Sovereign could stand on): nothing over one
     * block high from 5.5 out to 20.5 (the abyssal throne crumbles rings from 18 down to 6), the dome at least 18 over it.
     */
    public static final RuinArena THRONE_FLOOR = new RuinArena("throne floor", null,
            s -> s.is(Blocks.LIGHT) && s.getValue(net.minecraft.world.level.block.LightBlock.LEVEL) == 13, 5.5, 20.5, 1, 18);

    @Override
    public List<RuinArena> arenas() {
        return List.of(THRONE_FLOOR);
    }

    /**
     * Citadels found from these Abyss origins in the dev world (seed 1448277976; /celestialascent ruins find): core_c at
     * (760, 17, 520), core_a at (-4936, 17, -4904), core_b at (2152, 17, -3992) (the anchor's light block, a block over
     * the floor at fixed_y 16); every Abyss cell has one. The pieces:
     * an outpost, the reliquary (the vault's hall), the vault's antechamber and rooms, its spiral stair; the galleries as the
     * approach. The boss check: the Void Sovereign on the throne floor, brought to its third stage, its abyssal throne.
     */
    @Override
    public Tour tour() {
        return new Tour("celestialascent:abyss", new int[][]{{1000, 1000}, {-5000, -5000}, {2500, -4000}},
                new TourPieces("guard_hall|shrine", "reliquary", "vault_ante", "vault_ossuary|vault_chain_hall|vault_scriptorium", null, "gallery_",
                        "vault_stairs"),
                new BossCheck("celestialascent:void_sovereign", 0.3f, "abyssal_throne"));
    }
}

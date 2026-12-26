package com.celestialascent.guide;

import com.celestialascent.abyss.Abyss;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.economy.CoinTier;
import com.celestialascent.economy.Economy;
import com.celestialascent.empire.Empire;
import com.celestialascent.guide.GuideBook.Arg;
import com.celestialascent.guide.GuideBook.Builder;
import com.celestialascent.guide.GuideBook.Chapter;
import com.celestialascent.guide.GuideBook.EntityArg;
import com.celestialascent.guide.GuideBook.ItemArg;
import com.celestialascent.guide.GuideBook.KeyArg;
import com.celestialascent.guide.GuideBook.Stack;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.function.Supplier;

/**
 * The codex text. Every number here mirrors the game code (recipes, costs, health, cooldowns);
 * station recipes and crafting ids are checked by GuideTests.
 */
public final class GuideChapters {
    private GuideChapters() {}

    /** The inscriptions chapter: its fixed text here, the ruins' inscriptions added per player ({@link LoreEntries#expand}). */
    public static final String LORE = "lore";

    private static Builder chapter(String id, Supplier<? extends ItemLike> icon, String en, String de) {
        return new Builder(id, icon, en, de);
    }

    private static Arg i(Supplier<? extends ItemLike> item) {
        return new ItemArg(item);
    }

    private static Arg e(Supplier<? extends EntityType<?>> type) {
        return new EntityArg(type);
    }

    /** The ladder's eleven bosses, in BossReference.BOSSES order: the socket powers' paragraphs name them. */
    private static Arg[] ladder() {
        return new Arg[]{e(Titans.FROST_TITAN), e(Titans.TIDE_TITAN), e(Titans.STORM_TITAN), e(Titans.MAGMA_TITAN), e(Empire.SENTINEL),
                e(Empire.COLOSSUS), e(Stars.SERAPH), e(Stars.LEVIATHAN), e(Stars.HERALD), e(Abyss.VOID_SOVEREIGN), e(Ascendant.FIRST_ASCENDANT)};
    }

    private static final Arg ABILITY = new KeyArg("key.celestialascent.ability");
    private static final Arg TOGGLE = new KeyArg("key.celestialascent.toggle");

    private static Stack st(Supplier<? extends ItemLike> item, int count) {
        return new Stack(item, count);
    }

    private static Supplier<ItemLike> coin(CoinTier t) {
        return () -> Economy.coin(t);
    }

    public static final List<Chapter> ALL = List.of(
            // ------------------------------------------------------------------ getting started
            chapter("intro", Guide.CODEX, "Getting Started", "Erste Schritte")
                    .p("welcome",
                            "Celestial Ascent is a ladder of bosses beyond netherite and the Ender Dragon. Each boss drops what you need to reach the next one, and every step gives you a stronger armor set.",
                            "Celestial Ascent ist eine Leiter aus Bossen jenseits von Netherit und dem Enderdrachen. Jeder Boss lässt fallen, was du für den nächsten brauchst, und jede Stufe bringt dir ein stärkeres Rüstungsset.")
                    .h("ladder", "The ladder", "Die Leiter")
                    .p("ladder.list",
                            "1. Elemental Titans: Titan armor\n2. Ender Dragon: Dragon Heart\n3. Lost Ender Empire: Imperial armor\n4. Fallen Stars: Stellar armor\n5. The Abyss: Void armor\n6. Ascension: Ascendant armor",
                            "1. Elementar-Titanen: Titanenrüstung\n2. Enderdrache: Drachenherz\n3. Verlorenes Ender-Imperium: Imperiale Rüstung\n4. Gefallene Sterne: Stellare Rüstung\n5. Der Abgrund: Leerenrüstung\n6. Aufstieg: Aufgestiegene Rüstung")
                    .tip("ladder.tip",
                            "The first page of this book always shows your next step. Click it to jump to the right chapter.",
                            "Die erste Seite dieses Buchs zeigt immer deinen nächsten Schritt. Klicke darauf, um zum passenden Kapitel zu springen.")
                    .h("prepare", "Before you start", "Bevor du loslegst")
                    .p("prepare.text",
                            "Get full netherite armor with good enchantments first. Titan armor is forged from netherite pieces, and it keeps their enchantments, so they are not wasted.",
                            "Besorg dir zuerst volle Netheritrüstung mit guten Verzauberungen. Titanenrüstung wird aus Netheritteilen geschmiedet und behält deren Verzauberungen, sie sind also nicht verloren.")
                    .h("bosses", "Fighting bosses", "Bosse bekämpfen")
                    .p("bosses.text",
                            "One hit can take at most 8%% of a boss's health, so it takes many hits. Bosses can't be lured more than 48 blocks from their altar, and they teleport to you if you hide on a pillar.",
                            "Ein Treffer nimmt höchstens 8 %% der Lebenspunkte eines Bosses, du brauchst also viele Treffer. Bosse lassen sich nicht weiter als 48 Blöcke von ihrem Altar weglocken und teleportieren sich zu dir, wenn du dich auf einer Säule versteckst.")
                    .h("stages", "Three stages", "Drei Stufen")
                    .p("stages.text",
                            "Every boss evolves twice: at two thirds and at one third of its health new parts grow out of it, it changes colour and learns new attacks. A banner announces each stage, and the boss bar keeps showing it.",
                            "Jeder Boss entwickelt sich zweimal: Bei zwei Dritteln und bei einem Drittel seiner Lebenspunkte wachsen ihm neue Teile, er verändert seine Farben und lernt neue Angriffe. Ein Banner kündigt jede Stufe an, und die Lebensleiste zeigt sie weiter an.")
                    .tip("stages.ultimate",
                            "In its third stage every boss has an ultimate attack of its own. When it starts, your action bar tells you how to survive it.",
                            "In der dritten Stufe hat jeder Boss einen eigenen Ultimate-Angriff. Wenn er beginnt, sagt dir die Aktionsleiste, wie du ihn überlebst.")
                    .p("bosses.team",
                            "Playing together? A boss gets 20%% more health for each extra player nearby. Everyone who dealt at least 5%% of its health in damage gets their own loot.",
                            "Spielt ihr zusammen? Ein Boss bekommt für jeden weiteren Spieler in der Nähe 20 %% mehr Lebenspunkte. Jeder, der mindestens 5 %% seiner Lebenspunkte als Schaden verursacht hat, bekommt eigene Beute.")
                    .p("bosses.stars",
                            "The first time you defeat a boss, its constellation appears in your night sky and you get a small permanent bonus.",
                            "Wenn du einen Boss zum ersten Mal besiegst, erscheint sein Sternbild an deinem Nachthimmel und du bekommst einen kleinen dauerhaften Bonus.")
                    .h("keys", "Keys", "Tasten")
                    .p("keys.text",
                            "%s uses your armor's ability. %s is its second key: it switches an effect on or off (for example night vision), and at set stage V it calls a set's second power (Primal Force, Imperial Command). You can change both under Options, Controls.",
                            "%s löst die Fähigkeit deiner Rüstung aus. %s ist ihre zweite Taste: Sie schaltet einen Effekt ein oder aus (zum Beispiel Nachtsicht) und ruft auf Set-Stufe V die zweite Kraft eines Sets (Urgewalt, Kaiserlicher Befehl). Du kannst beide unter Optionen, Steuerung ändern.",
                            ABILITY, TOGGLE)
                    .tip("lost",
                            "Lost this book? Craft a new one from a book and an amethyst shard.",
                            "Buch verloren? Stell aus einem Buch und einem Amethystsplitter ein neues her.")
                    .craft("celestial_codex")
                    .build(),

            // ------------------------------------------------------------------ economy
            chapter("economy", coin(CoinTier.GOLD), "Coins & Trade", "Münzen & Handel")
                    .p("coins",
                            "Aster coins come in seven tiers. Each is worth ten of the tier below:",
                            "Aster-Münzen gibt es in sieben Stufen. Jede ist zehn Münzen der Stufe darunter wert:")
                    .items(st(coin(CoinTier.COPPER), 1), st(coin(CoinTier.SILVER), 1), st(coin(CoinTier.GOLD), 1), st(coin(CoinTier.TITAN), 1),
                            st(coin(CoinTier.ENDER), 1), st(coin(CoinTier.STAR), 1), st(coin(CoinTier.VOID), 1))
                    .p("coins.values",
                            "%s 1\n%s 10\n%s 100\n%s 1,000\n%s 10,000\n%s 100,000\n%s 1,000,000",
                            "%s 1\n%s 10\n%s 100\n%s 1.000\n%s 10.000\n%s 100.000\n%s 1.000.000",
                            i(coin(CoinTier.COPPER)), i(coin(CoinTier.SILVER)), i(coin(CoinTier.GOLD)), i(coin(CoinTier.TITAN)),
                            i(coin(CoinTier.ENDER)), i(coin(CoinTier.STAR)), i(coin(CoinTier.VOID)))
                    .p("coins.earn",
                            "Your first coins come from a Banker villager (one emerald buys 5 Copper Asters), from boss loot and from Quest Boards.",
                            "Deine ersten Münzen bekommst du bei einem Bankier (ein Smaragd bringt 5 Kupferaster), als Bossbeute und an Auftragstafeln.")
                    .p("coins.split",
                            "Put any coin in the crafting grid to split it into ten of the tier below. To combine small coins, deposit them at a %s and withdraw bigger ones.",
                            "Leg eine Münze ins Handwerksfeld, um sie in zehn der Stufe darunter zu teilen. Um kleine Münzen zusammenzulegen, zahl sie an einem %s ein und heb größere ab.",
                            i(Economy.BANK_COUNTER))
                    .h("bank", "The bank", "Die Bank")
                    .p("bank.text",
                            "A %s keeps coins in your account. Your balance works at every bank, survives death, and shops and pylons can take payment from it.",
                            "Ein %s bewahrt Münzen auf deinem Konto auf. Dein Guthaben gilt an jeder Bank, bleibt beim Tod erhalten, und Läden und Pylonen können davon abbuchen.",
                            i(Economy.BANK_COUNTER))
                    .craft("bank_counter")
                    .h("shops", "Player shops", "Spielerläden")
                    .p("shops.text",
                            "Place a %s, fill its stock and set a price and bundle size. Buyers pay with coins or their bank balance, and the money goes straight into your account, even while you are offline.",
                            "Stell einen %s auf, füll sein Lager und leg Preis und Bündelgröße fest. Käufer zahlen mit Münzen oder ihrem Bankguthaben, und das Geld geht direkt auf dein Konto, auch wenn du offline bist.",
                            i(Economy.SHOP_STALL))
                    .craft("shop_stall")
                    .tip("shops.rent",
                            "Empty stalls in trade cities can be rented for 100 coins: sneak and right-click.",
                            "Freie Stände in Handelsstädten kannst du für 100 Münzen mieten: schleichen und rechtsklicken.")
                    .h("quests", "Quests and growing villages", "Aufträge und wachsende Dörfer")
                    .p("quests.text",
                            "A %s in a village offers three delivery quests each day. They pay coins and raise the village's prosperity. At each prosperity level the village builds something new by itself: stalls, cottages, a smithy, a watchtower.",
                            "Eine %s in einem Dorf bietet jeden Tag drei Lieferaufträge. Sie bringen Münzen und steigern den Wohlstand des Dorfes. Bei jeder Wohlstandsstufe baut das Dorf von selbst etwas Neues: Marktstände, Häuschen, eine Schmiede, einen Wachturm.",
                            i(Economy.QUEST_BOARD))
                    .craft("quest_board")
                    .h("jobs", "New villager jobs", "Neue Berufe")
                    .p("jobs.text",
                            "Place one of these next to a villager without a job:",
                            "Stell einen dieser Blöcke neben einen Dorfbewohner ohne Beruf:")
                    .items(st(Economy.BANK_COUNTER, 1), st(Economy.TITAN_ANVIL, 1), st(Economy.RELIC_PEDESTAL, 1))
                    .p("jobs.list",
                            "Banker (%s): trades emeralds, gold and diamonds for coins, later netherite scrap and totems.\n\nTitansmith (%s): maps to the Titan shrines and Elemental Sigils.\n\nRelic Dealer (%s): Nether Stars, Elytra, Dragon Heads, Stardust and more.",
                            "Bankier (%s): tauscht Smaragde, Gold und Diamanten gegen Münzen, später auch Netheritplatten und Totems.\n\nTitanenschmied (%s): Karten zu den Titanenschreinen und Elementarsiegel.\n\nReliquienhändler (%s): Netherstern, Elytren, Drachenköpfe, Sternenstaub und mehr.",
                            i(Economy.BANK_COUNTER), i(Economy.TITAN_ANVIL), i(Economy.RELIC_PEDESTAL))
                    .craft("titan_anvil")
                    .tip("jobs.pedestal",
                            "Relic Pedestals can't be crafted. You find them in trade cities.",
                            "Reliquiensockel kann man nicht herstellen. Du findest sie in Handelsstädten.")
                    .h("cities", "Trade cities", "Handelsstädte")
                    .p("cities.text",
                            "Rare walled cities on flat land in plains, meadows, deserts, savannas, taigas and snowy plains, each built in the style of its biome. Behind the four gates: the Star Spire with its floating crystal on the central plaza, a bank with two Bankers, a market hall with 8 stalls to rent, a relic pavilion with a Relic Dealer, the Titansmith's forge, an inn with beds and quest boards. Roads lead out to farms, a windmill, a stable and houses.",
                            "Seltene ummauerte Städte auf flachem Land in Ebenen, Wiesen, Wüsten, Savannen, Taigas und verschneiten Ebenen, jede im Stil ihres Bioms. Hinter den vier Toren: der Sternenturm mit seinem schwebenden Kristall auf dem Hauptplatz, eine Bank mit zwei Bankiers, eine Markthalle mit 8 Mietständen, ein Reliquienpavillon mit Reliquienhändler, die Schmiede des Titanenschmieds, ein Gasthaus mit Betten und Auftragstafeln. Straßen führen hinaus zu Feldern, einer Windmühle, einem Stall und Häusern.")
                    .p("cities.crystal",
                            "The %s on top of the Star Spire is yours to build with too: it floats, turns slowly and lights up its surroundings.",
                            "Den %s auf der Spitze des Sternenturms kannst du auch selbst bauen: Er schwebt, dreht sich langsam und erhellt seine Umgebung.",
                            i(Economy.CELESTIAL_CRYSTAL))
                    .craft("celestial_crystal")
                    .build(),

            // ------------------------------------------------------------------ boss fights (before the first boss)
            // The numbers mirror CelestialBoss (poise, stagger, scenes, minions), BossAi and GroundedEffect; GuideTests checks them.
            chapter("boss_fights", com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.BATTLEAXE), "Boss Fights", "Bosskämpfe")
                    .p("intro",
                            "Every boss in this mod fights by the same rules. Learn them here, and every fight gets a lot easier.",
                            "Alle Bosse dieser Mod kämpfen nach denselben Regeln. Wer sie kennt, hat in jedem Kampf deutlich bessere Karten.")
                    .h("zones", "Warning zones", "Warnzonen")
                    .p("zones.text",
                            "Before a big attack lands, the ground lights up in the boss's colour where it will hit. The marking fills up, and when it is full, the hit lands. Just before that, its rim flashes. Step out!",
                            "Bevor ein großer Angriff trifft, leuchtet der Boden in der Farbe des Bosses auf, genau dort, wo es einschlägt. Die Markierung füllt sich, und sobald sie voll ist, kracht es. Kurz davor blinkt ihr Rand auf. Raus da!")
                    .tip("zones.steady",
                            "A marking that is full from the start is a lingering hazard. Keep off until it fades.",
                            "Ist eine Markierung von Anfang an voll, bleibt die Gefahr eine Weile. Halt dich fern, bis sie verblasst.")
                    .h("rhythm", "Attack rhythm", "Angriffsrhythmus")
                    .p("rhythm.text",
                            "Every attack comes in three steps: wind-up, hit, recovery. During the wind-up the boss gets ready and its warning shows. While it recovers, it can't start a new attack: now it's your turn!",
                            "Jeder Angriff läuft in drei Schritten ab: Ausholen, Treffer, Erholung. Beim Ausholen macht sich der Boss bereit, und seine Warnung erscheint. Während er sich erholt, kann er keinen neuen Angriff beginnen: Jetzt bist du dran!")
                    .tip("rhythm.combo",
                            "Careful with combos: some bosses chain two or three attacks back to back. Your best opening comes after the last.",
                            "Vorsicht bei Kombos: Manche Bosse reihen zwei oder drei Angriffe direkt aneinander. Die beste Gelegenheit kommt nach dem letzten.")
                    .h("exhaustion", "Exhaustion", "Erschöpfung")
                    .p("exhaustion.text",
                            "Hit a boss hard and fast and it reels: losing 9%% of its health within 3 seconds, or finishing an ultimate, exhausts it for 2.5 seconds. Meanwhile it can't attack, takes 25%% more damage, and its bar says \"Exhausted\". One hit alone is never enough: it takes two hard hits in quick succession, or several quick ones.",
                            "Setzt du einem Boss hart und schnell zu, gerät er ins Taumeln: Verliert er 9 %% seiner Lebenspunkte innerhalb von 3 Sekunden oder beendet er einen Ultimate-Angriff, ist er 2,5 Sekunden lang erschöpft. Währenddessen greift er nicht an, nimmt 25 %% mehr Schaden, und auf seiner Leiste steht „Erschöpft“. Ein einzelner Treffer reicht nie: Es braucht zwei harte Treffer kurz nacheinander oder mehrere schnelle.")
                    .tip("exhaustion.tip",
                            "Every attacker counts: you, your pets and golems, even other mobs. Lava, fire and other damage without an attacker don't. Damage can exhaust a boss at most once every 20 seconds, an ultimate every time.",
                            "Jeder Angreifer zählt: du, deine Haustiere und Golems, sogar andere Kreaturen. Lava, Feuer und anderer Schaden ohne Angreifer zählen nicht. Schaden kann einen Boss höchstens alle 20 Sekunden erschöpfen, ein Ultimate-Angriff jedes Mal.")
                    .h("scenes", "Scenes", "Szenen")
                    .p("scenes.text",
                            "A boss's entrance, each stage change and its death play as short scenes with black bars and a title card. Meanwhile the boss can't be hurt and doesn't attack. A stage change also pushes everyone back with a shockwave.",
                            "Der Auftritt eines Bosses, jeder Stufenwechsel und sein Tod laufen als kurze Szenen mit schwarzen Balken und Titeleinblendung ab. Währenddessen ist der Boss unverwundbar und greift nicht an. Ein Stufenwechsel stößt außerdem alle mit einer Druckwelle zurück.")
                    .tip("scenes.tip",
                            "Use the pause to heal up. If everyone nearby has beaten the boss before, its entrance is short. Server owners can turn scenes off in the config (cinematicScenes).",
                            "Nutz die Pause zum Heilen. Haben alle in der Nähe den Boss schon besiegt, ist sein Auftritt kurz. Serverbetreiber können die Szenen in der Konfiguration abschalten (cinematicScenes).")
                    .h("arena", "The arena", "Die Arena")
                    .p("arena.text",
                            "Bosses reshape the land around them: ice, water, pillars, cracks in the floor. Don't worry: everything is put back after the fight, and chests and other containers are never touched.",
                            "Bosse verändern das Gelände um sich herum: Eis, Wasser, Säulen, Risse im Boden. Keine Sorge: Nach dem Kampf wird alles wiederhergestellt, und Truhen und andere Behälter rühren sie nie an.")
                    .p("arena.rules",
                            "Blocks a boss placed drop nothing. Bosses leave the ground alone where mob griefing is off (the mobGriefing game rule, or a land claim) or when server owners turn arena changes off in the config (arenaChanges).",
                            "Blöcke, die ein Boss gesetzt hat, lassen nichts fallen. Bosse lassen das Gelände in Ruhe, wo Mob-Griefing verboten ist (Spielregel mobGriefing oder ein geschütztes Grundstück) oder wenn Serverbetreiber die Arena-Veränderungen in der Konfiguration abschalten (arenaChanges).")
                    .h("minions", "Minions", "Schergen")
                    .p("minions.text",
                            "From the second stage on, bosses call minions: two at the first stage change, three at the second, and some attacks call more. There are never more than 4 at once. Minions die with their boss and drop nothing.",
                            "Ab der zweiten Stufe ruft ein Boss Schergen herbei: zwei beim ersten Stufenwechsel, drei beim zweiten, und manche Angriffe rufen weitere. Mehr als 4 sind es nie gleichzeitig. Schergen sterben mit ihrem Boss und lassen nichts fallen.")
                    .p("minions.sovereign",
                            "The Void Sovereign calls its own Void Wraiths instead.",
                            "Der Leerenherrscher ruft stattdessen seine eigenen Leerengeister.")
                    .h("cheese", "No cheese", "Keine faulen Tricks")
                    .p("cheese.ranged",
                            "Bosses see through the usual tricks. Shoot one only from afar, and it comes for you or raises a ward that bounces your arrows back.",
                            "Bosse durchschauen die üblichen Tricks. Beschießt du einen nur aus sicherer Entfernung, kommt er zu dir oder errichtet einen Schutzschild, der deine Pfeile zurückwirft.")
                    .p("cheese.air",
                            "Taking to the sky? A boss on the ground pulls you down, and you are \"Grounded\" for 5 seconds: no gliding, no flying, no Slow Falling. The fall hurts, but never more than 4 hearts. Flying bosses simply follow you.",
                            "Hoch hinaus? Ein Boss am Boden holt dich herunter, und du bist 5 Sekunden lang „Geerdet“: kein Gleiten, kein Fliegen, kein Sanfter Fall. Der Sturz tut weh, kostet aber nie mehr als 4 Herzen. Fliegende Bosse folgen dir einfach.")
                    .p("cheese.hide",
                            "Hiding behind a wall or down a hole? After a few seconds the boss breaks through your cover or suddenly stands right next to you.",
                            "Versteckst du dich hinter einer Mauer oder in einem Loch? Nach ein paar Sekunden bricht der Boss durch deine Deckung oder steht plötzlich direkt neben dir.")
                    .build(),

            // ------------------------------------------------------------------ difficulty (B1)
            // The numbers mirror Preset, the default scalePerPlayer, GearScore, GearScaling, FightPace and CelestialBoss
            // (SCALING_EVERY, PARTICIPANT_RADIUS); the German words those of the config's comments. GuideTests checks them.
            chapter("difficulty", com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.ASCENDANT, com.celestialascent.weapons.WeaponKind.SWORD), "Difficulty", "Schwierigkeit")
                    .p("intro",
                            "How hard the bosses are is the server owner's choice: one setting in the config, the difficulty preset, applies to every boss. Standard is the default, and it is how this book describes every boss.",
                            "Wie schwer die Bosse sind, entscheidet der Serverbetreiber: Eine Einstellung in der Konfiguration, die Schwierigkeitsstufe, gilt für alle Bosse. Standard ist voreingestellt, und so beschreibt dieses Buch jeden Boss.")
                    .h("presets", "Three presets", "Drei Stufen")
                    .p("presets.list",
                            "Relaxed: 70%% health, 70%% damage, 25%% more time between attacks, 15%% more health for each extra player instead of 20%%. Bosses ignore your gear and have no minimum fight length.\n\nStandard: the bosses as this book describes them, with 20%% more health for each extra player. They adapt to your gear at half strength.\n\nModpack Finale: 125%% health, 150%% damage, 20%% less time between attacks, 25%% more health for each extra player instead of 20%%. Bosses adapt to your gear in full. Their boss bars show a ✦ after the name.",
                            "Entspannt: 70 %% Lebenspunkte, 70 %% Schaden, 25 %% mehr Zeit zwischen den Angriffen, für jeden weiteren Spieler 15 %% mehr Lebenspunkte statt 20 %%. Bosse achten nicht auf die Ausrüstung und haben keine Mindestkampfdauer.\n\nStandard: die Bosse, wie dieses Buch sie beschreibt, mit 20 %% mehr Lebenspunkten für jeden weiteren Spieler. Sie passen sich mit halber Stärke an die Ausrüstung an.\n\nModpack-Finale: 125 %% Lebenspunkte, 150 %% Schaden, 20 %% weniger Zeit zwischen den Angriffen, für jeden weiteren Spieler 25 %% mehr Lebenspunkte statt 20 %%. Bosse schätzen die Ausrüstung voll ein. Ihre Lebensleisten zeigen ein ✦ hinter dem Namen.")
                    .tip("presets.pace",
                            "The pace changes only the pauses between attacks: wind-ups and warning zones take as long under every preset, so every attack stays just as easy to read.",
                            "Das Tempo ändert nur die Pausen zwischen den Angriffen: Ausholen und Warnzonen dauern auf jeder Schwierigkeitsstufe gleich lang, jeder Angriff bleibt also genauso gut zu erkennen.")
                    .tip("presets.config",
                            "Server owners: bosses.preset = relaxed, standard or finale. Each boss also has a section of its own (bosses.frost_titan and so on) to change just its values. Operators can check the nearest boss with /celestialascent boss info: its preset and values, each player's gear score and how much damage its minimum fight length lets through right now.",
                            "Für Serverbetreiber: bosses.preset = relaxed, standard oder finale. Jeder Boss hat außerdem einen eigenen Abschnitt (bosses.frost_titan und so weiter), um nur seine Werte zu ändern. Operatoren prüfen den nächsten Boss mit /celestialascent boss info: Schwierigkeitsstufe und Werte, den Ausrüstungswert jedes Spielers und wie viel Schaden seine Mindestkampfdauer gerade durchlässt.")
                    .h("gear", "Your gear", "Deine Ausrüstung")
                    .p("gear.text",
                            "When the fight starts and every 5 seconds after, bosses size up the gear of every player within 64 blocks: the best melee weapon on your hotbar and your armor. If your weapon is stronger than the one this mod gives you before that boss, the boss gets more health; if your armor is stronger, it hits harder: at most 4 times its health and 2.5 times its damage. Weaker gear never makes a boss weaker.",
                            "Zu Beginn des Kampfes und danach alle 5 Sekunden schätzen Bosse die Ausrüstung aller Spieler im Umkreis von 64 Blöcken ein: die beste Nahkampfwaffe in deiner Schnellzugriffsleiste und deine Rüstung. Ist deine Waffe stärker als die, die dir diese Mod vor diesem Boss gibt, bekommt er mehr Lebenspunkte; ist deine Rüstung stärker, schlägt er härter zu: höchstens das 4-Fache seiner Lebenspunkte und das 2,5-Fache seines Schadens. Schwächere Ausrüstung macht einen Boss nie schwächer.")
                    .p("gear.score",
                            "Your weapon counts with its damage, enchantments and effects such as Strength included, times its attack speed, but at most 2 hits a second, since a boss can't be hit more often than that. Your armor counts as how many typical hits of that boss you can take at your world's difficulty (Easy, Normal or Hard), with your health, armor, armor toughness and Protection.",
                            "Deine Waffe zählt mit ihrem Schaden samt Verzauberungen und Effekten wie Stärke, mal ihre Angriffsgeschwindigkeit, aber höchstens 2 Treffer pro Sekunde, denn öfter lässt sich ein Boss nicht treffen. Deine Rüstung zählt danach, wie viele typische Treffer dieses Bosses du bei der Schwierigkeit deiner Welt (Einfach, Normal oder Schwer) aushältst, mit Lebenspunkten, Rüstung, Rüstungshärte und Schutz.")
                    .tip("gear.counters",
                            "A weapon a boss is weak to doesn't count extra, and neither do your constellations or your gear's evolution stages: bringing the right weapon or climbing the ladder never makes a boss tougher. A full armor set's bonuses do count, since they come from the gear itself.",
                            "Eine Waffe, gegen die ein Boss schwach ist, zählt nicht extra, deine Sternbilder und die Entwicklungsstufen deiner Ausrüstung auch nicht: Die richtige Waffe oder dein Weg die Leiter hinauf macht einen Boss nie zäher. Die Boni eines vollen Rüstungssets zählen dagegen, denn sie kommen von der Ausrüstung selbst.")
                    .p("gear.group",
                            "In a group, the boss takes the average. Weaker gear counts as if it matched the mod's, so a weakly geared friend doesn't soften the boss, while a far better-geared player still raises it. Players in creative or spectator mode don't count for the gear.",
                            "In einer Gruppe nimmt der Boss den Durchschnitt. Schwächere Ausrüstung zählt wie die Ausrüstung, die die Mod vor dem Boss vorsieht: Ein schwach ausgerüsteter Freund macht den Boss also nicht leichter, ein weit besser ausgerüsteter Spieler macht ihn dagegen stärker. Spieler im Kreativ- oder Zuschauermodus zählen bei der Ausrüstung nicht mit.")
                    .tip("gear.ratchet",
                            "Bringing out your best weapon later doesn't help: as long as a boss lives, each player counts with the best gear they have shown it. A chat line tells you when a boss adapts noticeably to your gear, and by how much. Server owners can turn it off in the config (showScaling).",
                            "Die beste Waffe erst später hervorzuholen, hilft nicht: Solange ein Boss lebt, zählt jeder Spieler mit der besten Ausrüstung, die er ihm gezeigt hat. Passt sich ein Boss merklich an eure Ausrüstung an, sagt dir eine Chatzeile, wie stark. Serverbetreiber können sie in der Konfiguration abschalten (showScaling).")
                    .tip("gear.loot",
                            "Loot stays fair: each hit counts as a share of the boss's maximum health at that moment, so a better-geared player joining later never costs anyone their loot.",
                            "Die Beute bleibt fair: Jeder Treffer zählt als Anteil an den maximalen Lebenspunkten, die der Boss in diesem Moment hat. Kommt später ein besser ausgerüsteter Spieler dazu, kostet das niemanden seine Beute.")
                    .h("net", "No melting", "Kein Wegschmelzen")
                    .p("net.text",
                            "Every boss has a target fight length: how long a fight against it takes under Standard with the gear this mod gives you. Its minimum fight length is 40%% of that under Standard and 70%% under Modpack Finale: in any 5 seconds a boss loses at most the share of its health this allows.",
                            "Jeder Boss hat eine Ziel-Kampfdauer: So lange dauert ein Kampf gegen ihn unter Standard mit der Ausrüstung, die dir diese Mod gibt. Seine Mindestkampfdauer beträgt unter Standard 40 %% davon, unter Modpack-Finale 70 %%. In 5 Sekunden verliert ein Boss also höchstens den Anteil seiner Lebenspunkte, den das erlaubt.")
                    .p("net.burst",
                            "Weapons, arrows, pets, turrets, magic and damage over time all count. A short burst gets through; only damage that comes too fast for too long is held back. Then the boss shimmers with a soft chime, and what it holds back still counts toward exhausting it, as long as it has an attacker.",
                            "Waffen, Pfeile, Haustiere, Geschütztürme, Magie und Schaden über Zeit zählen alle. Eine kurze Salve kommt durch; zurückgehalten wird nur Schaden, der zu lange zu schnell kommt. Dann schimmert der Boss, ein leiser Klang ertönt, und was er zurückhält, zählt trotzdem zur Erschöpfung, sofern es einen Angreifer gibt.")
                    .tip("net.exceptions",
                            "Under Relaxed there is no minimum fight length. The Sentinel Constructs the Ender Colossus calls to its side never have one, and they don't adapt to your gear either: both are meant for the boss itself.",
                            "Unter Entspannt gibt es keine Mindestkampfdauer. Die Wächterkonstrukte, die der Ender-Koloss zu Hilfe ruft, haben nie eine und passen sich auch nicht an die Ausrüstung an: Beides ist auf den Boss selbst ausgelegt.")
                    .build(),

            // ------------------------------------------------------------------ ascension tiers (B2a)
            // "Ascension" / "Der Aufstieg" is the Ascendant armor's chapter, so this one is "Ascension Tiers". The numbers mirror
            // AscensionTier (DEFAULT_HEALTH, DEFAULT_DAMAGE, seals, splitters, splitterReward, hasTrophy, REINFORCED and cap,
            // RAGE_SHARE, RAGE_PACE), the add caps CelestialBoss.MAX_MINIONS, EnderColossus.ADD_CAP and VoidSovereign.WRAITH_CAP,
            // and OneShotCap; they quote the defaults, never a server's config. GuideTests.ascensionChapter checks them. German:
            // a boss's stages are "Kampfphasen" here, as "Stufe" is the tier.
            chapter("ascension_tiers", com.celestialascent.boss.ascension.AscensionItems.SEAL, "Ascension Tiers", "Aufstiegsstufen")
                    .p("intro",
                            "Every boss you have defeated can be fought again at a higher Ascension tier, from II to V. Each tier makes it stronger, and every win from tier II on pays Ascension Splitters and, the first time at each tier, a trophy.",
                            "Jeden Boss, den du besiegt hast, kannst du auf einer höheren Aufstiegsstufe erneut bekämpfen, von II bis V. Jede Stufe macht ihn stärker, und jeder Sieg ab Stufe II bringt Aufstiegssplitter, der erste auf jeder Stufe außerdem eine Trophäe.")
                    .h("choose", "Choosing a tier", "Eine Stufe wählen")
                    .p("choose.text",
                            "Sneak and right-click a boss's summoning block, with an empty hand or anything that isn't a block, to cycle through the tiers you have unlocked there: a shrine's altar, the Imperial Pylon, the Empty Throne or a Celestial's altar. Your action bar shows each tier and its cost. Then summon as usual: the boss comes at that tier, and your action bar confirms the tier and what it cost. The block remembers each player's choice; tier I is the normal fight. A block in your main hand, or in your off hand while your main hand is empty, is placed as always.",
                            "Schleiche und klicke mit Rechts auf den Beschwörungsblock eines Bosses, mit leerer Hand oder einem Gegenstand, der kein Block ist, um die Stufen durchzugehen, die du dort freigeschaltet hast: den Altar eines Schreins, den Imperialen Pylon, den Leeren Thron oder den Altar eines Himmlischen. Deine Aktionsleiste zeigt jede Stufe und ihre Kosten. Dann beschwörst du wie gewohnt: Der Boss erscheint auf dieser Stufe, und die Aktionsleiste bestätigt Stufe und Kosten. Der Block merkt sich die Wahl jedes Spielers; Stufe I ist der normale Kampf. Ein Block in der Haupthand, oder in der Nebenhand bei leerer Haupthand, wird wie immer gesetzt.")
                    .tip("choose.beacon",
                            "The Void Sovereign has no summoning block: sneak and use the Abyssal Beacon to cycle its tier. The beacon keeps the tier and shows it in its tooltip.",
                            "Der Leerenherrscher hat keinen Beschwörungsblock: Schleiche und benutze das Abgrundleuchtfeuer, um seine Stufe durchzugehen. Das Leuchtfeuer behält die Stufe und zeigt sie in seinem Tooltip.")
                    .tip("choose.unlock",
                            "A boss's tiers open with its first kill: then tier II is yours, and each win at the highest tier open to you opens the next. In a group, everyone who fought goes up one tier of their own, at most to the tier after the one beaten: a newcomer who helps at tier V opens tier II. A chat line tells you when a new tier opens.",
                            "Die Stufen eines Bosses öffnen sich mit dem ersten Sieg über ihn: Dann gehört dir Stufe II, und jeder Sieg auf der höchsten Stufe, die dir offensteht, öffnet die nächste. In einer Gruppe steigt jeder, der mitgekämpft hat, eine eigene Stufe auf, höchstens bis zu der Stufe nach der besiegten: Wer neu dazukommt und auf Stufe V mithilft, öffnet Stufe II. Eine Chatzeile sagt dir, wenn sich eine neue Stufe öffnet.")
                    .tip("choose.pylon",
                            "The Imperial Pylon calls its guardian by itself when you come near: it comes at the tier of the nearest player who chose tier II or higher there, paid from that player's inventory. If that player can't pay, it comes at tier I.",
                            "Der Imperiale Pylon ruft seinen Wächter von selbst, wenn du näher kommst: Er erscheint auf der Stufe des nächsten Spielers, der dort Stufe II oder höher gewählt hat, bezahlt aus dessen Inventar. Kann dieser Spieler nicht bezahlen, erscheint er auf Stufe I.")
                    .tip("choose.altar",
                            "The Ascension Altar is the Ascendant armor's station and the First Ascendant's summoning block: sneak and right-click it to choose his tier, use a Zenith Sigil on it to ascend, and right-click it with anything else to open the station.",
                            "Der Aufstiegsaltar ist die Station der Aufgestiegenen Rüstung und der Beschwörungsblock des Ersten Aufgestiegenen: Schleiche und klicke mit Rechts darauf, um seine Stufe zu wählen, benutze ein Zenitsiegel darauf, um aufzusteigen, und klicke mit allem anderen mit Rechts darauf, um die Station zu öffnen.")
                    .h("costs", "Costs", "Kosten")
                    .p("costs.text",
                            "On top of the usual offering, tier II costs 1 Ascension Seal, tier III 1 seal and 1 Ascension Splitter of that boss, tier IV 1 seal and 2 splitters, tier V 1 seal and 3 splitters. If you can't pay, your action bar says what is missing, and nothing is taken. A lost fight costs only what you paid.",
                            "Zusätzlich zum üblichen Opfer kostet Stufe II 1 Aufstiegssiegel, Stufe III 1 Aufstiegssiegel und 1 Aufstiegssplitter dieses Bosses, Stufe IV 1 Aufstiegssiegel und 2 Aufstiegssplitter, Stufe V 1 Aufstiegssiegel und 3 Aufstiegssplitter. Kannst du nicht bezahlen, sagt dir die Aktionsleiste, was fehlt, und dir wird nichts abgenommen. Ein verlorener Kampf kostet nur, was du bezahlt hast.")
                    .craft("ascension_seal")
                    .tip("costs.seal",
                            "A seal is made from any boss core (the four titan cores, the Colossus Core, a Dormant Star Core or the Void Heart) and 4 gold ingots. The Sentinel Construct's drops are no core: climbing it takes another boss's.",
                            "Ein Aufstiegssiegel entsteht aus einem beliebigen Bosskern (den vier Titanenkernen, dem Kolosskern, einem Ruhenden Sternkern oder dem Leerenherz) und 4 Goldbarren. Was das Wächterkonstrukt fallen lässt, ist kein Kern: Wer es herausfordert, nimmt den eines anderen Bosses.")
                    .h("tiers", "What a tier changes", "Was eine Stufe ändert")
                    .p("tiers.list",
                            "Tier II, Empowered: 120%% health, 125%% damage.\n\nTier III, Unbound: 140%% health, 150%% damage, and the boss uses the attacks and combos of its next stage one stage early (a boss whose attacks no stage gates gets its combos 20%% faster instead). Its heals and shields keep their usual stage.\n\nTier IV, Besieging: 160%% health, 175%% damage, up to 50%% more minions and adds at once (6 instead of 4; the Ender Colossus's Sentinel Constructs and Riftlings together 9 instead of 6, the Void Sovereign's Void Wraiths 6 instead of 4), and its hazards and lingering zones last 50%% longer.\n\nTier V, Relentless: 180%% health, 200%% damage, and the first time its health drops below 25%% it flies into a rage for the rest of the fight: its bar turns red, and it attacks faster, with 20%% less time between its attacks. Its heals and shields keep their pace, and wind-ups and warning zones take as long as ever.",
                            "Stufe II, Erstarkt: 120 %% Lebenspunkte, 125 %% Schaden.\n\nStufe III, Entfesselt: 140 %% Lebenspunkte, 150 %% Schaden, und der Boss setzt die Angriffe und Kombos seiner nächsten Kampfphase eine Kampfphase früher ein (ein Boss, dessen Angriffe keine Kampfphase begrenzt, bekommt stattdessen 20 %% schnellere Kombos). Heilung und Schilde bleiben in ihrer gewohnten Kampfphase.\n\nStufe IV, Bedrängend: 160 %% Lebenspunkte, 175 %% Schaden, bis zu 50 %% mehr Schergen und Helfer gleichzeitig (6 statt 4; beim Ender-Koloss Wächterkonstrukte und Risswichte zusammen 9 statt 6, beim Leerenherrscher 6 Leerengeister statt 4), und seine Gefahren und Zonen am Boden bleiben 50 %% länger.\n\nStufe V, Unerbittlich: 180 %% Lebenspunkte, 200 %% Schaden, und sinkt er zum ersten Mal unter 25 %% seiner Lebenspunkte, gerät er für den Rest des Kampfes in Raserei: Seine Leiste färbt sich rot, und er greift schneller an, mit 20 %% weniger Zeit zwischen seinen Angriffen. Heilung und Schilde behalten ihr Tempo, und Ausholen und Warnzonen dauern so lange wie immer.")
                    .tip("tiers.breather",
                            "From tier IV on, two bosses still leave you room: the Frost Titan raises no new ice walls while its walls still stand, and after the Void Sovereign's crumbled floor has come back, you get as long a pause before it can crumble again as at tier I under the same preset (a rage still shortens it).",
                            "Ab Stufe IV lassen dir zwei Bosse trotzdem Luft: Der Frosttitan lässt keine neuen Eismauern wachsen, solange seine Mauern noch stehen, und ist der zerbröckelte Boden des Leerenherrschers zurück, bleibt dir bis zum nächsten Zerbröckeln so viel Zeit wie auf Stufe I bei gleicher Schwierigkeitsstufe (eine Raserei verkürzt sie weiterhin).")
                    .tip("tiers.keep",
                            "Each tier keeps what the tiers below it add and comes on top of the difficulty preset: everything in the Difficulty chapter still applies. From tier II on, the boss bar shows the tier as a Roman numeral after the boss's name (and after the ✦ of Modpack Finale), and the intro card shows it with its name, as in \"Tier IV · Besieging\".",
                            "Jede Stufe behält, was die Stufen darunter hinzufügen, und kommt zur Schwierigkeitsstufe des Servers hinzu: Alles aus dem Kapitel Schwierigkeit gilt weiter. Ab Stufe II zeigt die Lebensleiste die Stufe als römische Zahl hinter dem Namen des Bosses (und hinter dem ✦ von Modpack-Finale), und die Titeleinblendung zeigt sie mit ihrem Namen, etwa „Stufe IV · Bedrängend“.")
                    .tip("tiers.cap",
                            "A safety rule against one-shots: wearing the armor you can have by that boss (Protection IV on every piece), no single hit of the boss, its minions, its projectiles or its hazards takes more than 16 health (8 hearts) from you, whatever the tier, the difficulty preset and the world's difficulty. Starward, Steadfastness and your armor set's abilities still cut that hit further.",
                            "Eine Schutzregel gegen tödliche Einzeltreffer: In der Rüstung, die du bis zu diesem Boss haben kannst (Schutz IV auf jedem Teil), nimmt dir kein einzelner Treffer des Bosses, seiner Schergen, seiner Geschosse oder seiner Gefahren mehr als 16 Lebenspunkte (8 Herzen), egal auf welcher Stufe, bei welcher Schwierigkeitsstufe des Servers und welcher Schwierigkeit der Welt. Sternenwehr, Standhaftigkeit und die Fähigkeiten deines Rüstungssets verringern diesen Treffer noch weiter.")
                    .tip("tiers.config",
                            "Server owners: the config's section ascension holds enabled (false: only tier I, the normal fight), healthPerTier and damagePerTier (the health and damage of tiers II to V; this book quotes their defaults).",
                            "Für Serverbetreiber: Der Abschnitt ascension der Konfiguration enthält enabled (false: nur Stufe I, der normale Kampf), healthPerTier und damagePerTier (Lebenspunkte und Schaden der Stufen II bis V; dieses Buch nennt ihre Standardwerte).")
                    .h("rewards", "Rewards", "Belohnungen")
                    .p("rewards.text",
                            "Every win from tier II on pays Ascension Splitters of that boss to everyone who gets their own loot: one fewer than the tier, so 1 at tier II, 2 at III, 3 at IV, 4 at V, on top of its normal loot. Your first win at each tier with your own loot also brings a trophy: the boss in miniature on a plinth, framed in bronze for tier II, silver for III, gold for IV and starlight for V. It keeps its boss and tier when you break it.",
                            "Jeder Sieg ab Stufe II bringt jedem, der eigene Beute bekommt, Aufstiegssplitter dieses Bosses: einen weniger als die Stufe, also 1 auf Stufe II, 2 auf III, 3 auf IV, 4 auf V, zusätzlich zu seiner normalen Beute. Dein erster Sieg auf jeder Stufe, bei dem du eigene Beute bekommst, bringt außerdem eine Trophäe: den Boss in Miniatur auf einem Sockel, gerahmt in Bronze für Stufe II, Silber für III, Gold für IV und Sternenlicht für V. Sie behält ihren Boss und ihre Stufe, wenn du sie abbaust.")
                    .tip("rewards.codex",
                            "This book's first page lists the highest tier you have won at each boss: hover over the number of bosses defeated.",
                            "Die erste Seite dieses Buchs zeigt die höchste Stufe, die du bei jedem Boss gewonnen hast: Fahr mit der Maus über die Zahl der besiegten Bosse.")
                    .build(),

            // ------------------------------------------------------------------ the Trial (B2b)
            // "The Trial" / "Die Prüfung" (decision I; the ascendant chapter owns "Ascension"). It states the Trial as built
            // (coordinator amendment): the arrival south of C, the no-building rule with creative excepted and the bosses' own
            // blocks breakable (final fix), the pause sparing the players' things, a death keeping everything, the beacon's gap
            // (from the last click) and window (from the first), who a win pays and when, the refunds after a stop or a crash (a
            // won run none; the summoning rituals' stakes too). Its numbers mirror Rush (seals, splittersPerBoss, REWARD,
            // splitterReward), AscensionTier, TrialStart.ROSTER_RADIUS, TrialTimings.DEFAULT, TrialRun.MIN_GAP,
            // TrialFlow.HEAL_SHARE, TrialRecords.KEEP and the altar's recipe, its roster Rush.mayGo (the Great Rush takes only
            // those who have defeated him); it quotes no coin amount (the altar shows it, in the reader's number format).
            // GuideTests.trialChapter checks them. German: a tier is "Stufe", so the gear's stages are "Entwicklungsstufe" here.
            chapter("trial", com.celestialascent.trial.TrialItems.TRIAL_ALTAR, "The Trial", "Die Prüfung")
                    .p("intro",
                            "The Trial sends a group through the bosses of a region one after another, in an arena of its own: a rush. Win it, and every boss of the rush counts as beaten at the rush's tier.",
                            "Die Prüfung schickt eine Gruppe nacheinander durch die Bosse einer Region, in einer eigenen Arena: ein Ansturm. Gewinnst du ihn, zählt jeder Boss des Ansturms als auf der Stufe des Ansturms besiegt.")
                    .h("rushes", "The rushes", "Die Anstürme")
                    .p("rushes.text",
                            "Titans: the Frost Titan, the Tide Titan, the Storm Titan and the Magma Titan. Empire & Abyss: the Sentinel Construct, the Ender Colossus and the Void Sovereign. Stars: the Astral Seraph, the Nebula Leviathan and the Sun Herald. The bosses come in this order, and each of these three rushes opens once you have defeated each of its bosses once. Great Rush: all eleven in turn, from the Frost Titan to the First Ascendant, open once you have won the other three rushes at any tier and defeated the First Ascendant once. Its last act is in the Zenith: after the Void Sovereign the group is taken up to a throne of its own, where the First Ascendant waits; there the sky stays bound until his armor breaks, and a fall is rescued as in his own fight.",
                            "Titanen: der Frosttitan, der Gezeitentitan, der Sturmtitan und der Magmatitan. Imperium & Abgrund: das Wächterkonstrukt, der Ender-Koloss und der Leerenherrscher. Sterne: der Astralseraph, der Nebelleviathan und der Sonnenherold. Die Bosse kommen in dieser Reihenfolge, und jeder dieser drei Anstürme öffnet sich, sobald du jeden seiner Bosse einmal besiegt hast. Großer Ansturm: alle elf nacheinander, vom Frosttitan bis zum Ersten Aufgestiegenen, offen, sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen und den Ersten Aufgestiegenen einmal besiegt hast. Sein letzter Akt spielt im Zenit: Nach dem Leerenherrscher wird die Gruppe zu einem eigenen Thron hinaufgebracht, wo der Erste Aufgestiegene wartet; dort bleibt der Himmel gebunden, bis seine Rüstung bricht, und ein Sturz wird aufgefangen wie in seinem eigenen Kampf.")
                    .h("altar", "The Trial Altar", "Der Prüfungsaltar")
                    .p("altar.text",
                            "Craft a Trial Altar from 4 Ascension Seals, 4 obsidian and a lodestone and right-click it. Choose a rush you have unlocked and a tier: at most the lowest tier you have unlocked among the rush's bosses. A run costs 1 Ascension Seal per boss, and from tier III on also splitters of each of its bosses, as many as a single summon at that tier costs (1 at tier III, 2 at IV, 3 at V). The player who starts pays, and everyone within 8 blocks of the altar goes along, whether or not they have unlocked the rush; on the Great Rush only those who have defeated the First Ascendant go along, and anyone else nearby stays behind and is told why. An altar runs one Trial at a time; other altars can start their own meanwhile.",
                            "Stelle einen Prüfungsaltar aus 4 Aufstiegssiegeln, 4 Obsidian und einem Leitstein her und klicke ihn mit Rechts an. Wähle einen Ansturm, den du freigeschaltet hast, und eine Stufe: höchstens die niedrigste Stufe, die du bei den Bossen des Ansturms freigeschaltet hast. Ein Durchgang kostet 1 Aufstiegssiegel je Boss und ab Stufe III außerdem Aufstiegssplitter jedes seiner Bosse, so viele, wie eine einzelne Beschwörung auf dieser Stufe kostet (1 auf Stufe III, 2 auf IV, 3 auf V). Wer startet, bezahlt, und jeder im Umkreis von 8 Blöcken kommt mit, ob er den Ansturm freigeschaltet hat oder nicht; beim Großen Ansturm kommt nur mit, wer den Ersten Aufgestiegenen besiegt hat, und wer sonst in der Nähe ist, bleibt zurück und erfährt, warum. An einem Altar läuft immer nur ein Durchgang; andere Altäre können derweil eigene starten.")
                    .craft("trial_altar")
                    .h("flow", "The run", "Der Durchgang")
                    .p("flow.text",
                            "The group arrives on the south side of a colosseum floating in a starry void, one for each run, facing its centre, where the bosses appear. The first comes 5 seconds after the arrival; then the bosses come one after another at the chosen tier, each with its short intro, and a bar names the next one and counts down to it. Between two bosses there is a 15-second pause: everyone below half health is healed to half (their effects stay), and the arena is cleared of minions, adds and the bosses' projectiles and restored (your own things stay: a thrown trident, a boat, an armor stand). Food and potions are allowed. Your time runs from the moment the first boss appears to the last boss's death, pauses included. 30 seconds after a win, everyone still in the arena is brought back to the altar.",
                            "Die Gruppe kommt auf der Südseite eines Kolosseums an, das in einer sternenklaren Leere schwebt, eines für jeden Durchgang, mit Blick auf seine Mitte, wo die Bosse erscheinen. Der erste kommt 5 Sekunden nach der Ankunft; danach kommen die Bosse nacheinander auf der gewählten Stufe, jeder mit seiner kurzen Einleitung, und eine Leiste nennt den nächsten und zählt bis zu ihm herunter. Zwischen zwei Bossen gibt es eine Pause von 15 Sekunden: Wer unter der Hälfte seiner Lebenspunkte ist, wird auf die Hälfte geheilt (seine Effekte bleiben), und die Arena wird von Schergen, Helfern und den Geschossen der Bosse geräumt und wiederhergestellt (deine eigenen Sachen bleiben: ein geworfener Dreizack, ein Boot, ein Rüstungsständer). Essen und Tränke sind erlaubt. Deine Zeit läuft vom Erscheinen des ersten Bosses bis zum Tod des letzten, Pausen eingeschlossen. 30 Sekunden nach einem Sieg wird jeder, der noch in der Arena ist, zum Altar zurückgebracht.")
                    .tip("flow.build",
                            "Nobody but a player in creative mode can place blocks in the Trial, fill or empty a bucket there (milk can still be drunk) or break the arena's blocks: take cover behind its pillars instead. The blocks the bosses raise can be broken as in any fight.",
                            "In der Prüfung kann niemand außer Spielern im Kreativmodus Blöcke setzen, einen Eimer füllen oder leeren (Milch kann man trotzdem trinken) oder die Blöcke der Arena abbauen: Geh stattdessen hinter ihren Säulen in Deckung. Die Blöcke, die die Bosse errichten, lassen sich wie in jedem Kampf abbauen.")
                    .h("death", "Death and leaving", "Tod und Verlassen")
                    .p("death.text",
                            "Nothing is lost in the Trial: if you die, you keep everything you carried, also what other mods' accessory slots held, and respawn beside the altar while it stands (else at your usual respawn point); the others fight on. Logging out or leaving the arena any other way also takes you out of the run; logged out, you are back at the altar when you log in again. When nobody is left in the arena, the run has failed and its costs are spent.",
                            "In der Prüfung geht nichts verloren: Stirbst du, behältst du alles, was du dabeihattest, auch was die Zubehörplätze anderer Mods enthielten, und erscheinst neben dem Altar wieder, solange er steht (sonst an deinem gewohnten Einstiegspunkt); die anderen kämpfen weiter. Wer sich abmeldet oder die Arena auf andere Weise verlässt, ist ebenfalls aus dem Durchgang; wer sich abgemeldet hat, ist beim nächsten Anmelden wieder am Altar. Ist niemand mehr in der Arena, ist der Durchgang gescheitert, und seine Kosten sind verbraucht.")
                    .tip("death.beacon",
                            "To give up, right-click the Return Beacon at the arena's south edge: it asks you to use it again, and a second right-click at least half a second after the last click and at most 5 seconds after the first takes you back to the altar (holding the button down counts as one use). After a win, one right-click brings you back at once.",
                            "Um aufzugeben, klicke mit Rechts auf das Rückkehrfeuer am Südrand der Arena: Es fragt nach, und ein zweiter Rechtsklick frühestens eine halbe Sekunde nach dem letzten Klick und spätestens 5 Sekunden nach dem ersten bringt dich zum Altar zurück (die gedrückt gehaltene Taste zählt als ein Klick). Nach einem Sieg bringt dich ein Rechtsklick sofort zurück.")
                    .tip("death.stop",
                            "If the server stops or crashes during a run, everyone who was still in the arena is back at the altar at their next login, and the player who paid gets the costs back then, unless the run was already won. What you paid for a boss summon at a shrine's altar, a Celestial's altar, the Empty Throne or with the Abyssal Beacon comes back the same way if a stop or crash cuts it short before the boss appears.",
                            "Hält der Server während eines Durchgangs an oder stürzt er ab, ist jeder, der noch in der Arena war, beim nächsten Anmelden wieder am Altar, und wer bezahlt hat, bekommt dann die Kosten zurück, außer der Durchgang war schon gewonnen. Was du für eine Beschwörung am Altar eines Schreins, am Altar eines Himmlischen, am Leeren Thron oder mit dem Abgrundleuchtfeuer bezahlt hast, bekommst du genauso zurück, wenn ein Anhalten oder Absturz des Servers sie unterbricht, bevor der Boss erscheint.")
                    .h("rewards", "Rewards", "Belohnungen")
                    .p("rewards.text",
                            "A win pays everyone who was alive in the arena when the last boss died: of each boss one and a half times the splitters a single win at that tier pays, rounded down (1 at tier II, 3 at III, 4 at IV, 6 at V; none at tier I), and coins worth one and a half times the normal coin loot of all the rush's bosses (the altar shows the amount). Your first win of each rush at each tier also brings a rush trophy, the rush's emblem on a plinth, framed in starstone for tier I, bronze for II, silver for III, gold for IV and starlight for V, and a Trial Star, a rare material that, with a Spark of the First, takes a piece of gear to stage V. A winner who dies before the last boss has gone gets it all at the respawn, and what does not fit in your inventory is handed over once you are back at the altar. The bosses of a rush drop nothing themselves, but the win counts at each of them as a win at the rush's tier, by the same rule as a single fight (see Ascension Tiers).",
                            "Ein Sieg belohnt jeden, der beim Tod des letzten Bosses lebend in der Arena war: von jedem Boss eineinhalbmal so viele Aufstiegssplitter, wie ein einzelner Sieg auf dieser Stufe bringt, abgerundet (1 auf Stufe II, 3 auf III, 4 auf IV, 6 auf V; keine auf Stufe I), und Münzen im Wert des Eineinhalbfachen der normalen Münzbeute aller Bosse des Ansturms (der Altar zeigt den Betrag). Dein erster Sieg jedes Ansturms auf jeder Stufe bringt außerdem eine Ansturm-Trophäe, das Wappen des Ansturms auf einem Sockel, gerahmt in Sternstein für Stufe I, Bronze für II, Silber für III, Gold für IV und Sternenlicht für V, und einen Prüfungsstern, ein seltenes Material, das mit einem Funken des Ersten ein Ausrüstungsteil auf Stufe V bringt. Stirbst du als Sieger, bevor der letzte Boss verschwunden ist, bekommst du alles beim Wiedererscheinen, und was nicht in dein Inventar passt, bekommst du, sobald du wieder am Altar bist. Die Bosse eines Ansturms lassen selbst nichts fallen, aber der Sieg zählt bei jedem von ihnen als Sieg auf der Stufe des Ansturms, nach derselben Regel wie ein einzelner Kampf (siehe Aufstiegsstufen).")
                    .tip("rewards.times",
                            "The altar shows the server's five best times for each rush and tier, with the winners' names.",
                            "Der Altar zeigt die fünf besten Zeiten des Servers für jeden Ansturm und jede Stufe, mit den Namen der Sieger.")
                    .tip("config",
                            "Server owners: trialEnabled in the config's section ascension turns the Trial off (false): the altar starts no new runs, and runs already going finish.",
                            "Für Serverbetreiber: trialEnabled im Abschnitt ascension der Konfiguration schaltet die Prüfung ab (false): Der Altar startet keine neuen Durchgänge, und laufende Durchgänge werden zu Ende gespielt.")
                    .build(),

            // ------------------------------------------------------------------ titans
            chapter("titans", Titans.CORES.get(Element.FROST), "Elemental Titans", "Elementar-Titanen")
                    .anchor("titans")
                    .p("intro",
                            "Four titans sleep in shrines across the world. Each one guards an element and drops its core when defeated.",
                            "Vier Titanen schlafen in Schreinen überall auf der Welt. Jeder hütet ein Element und lässt seinen Kern fallen, wenn er besiegt wird.")
                    .items(st(Titans.CORES.get(Element.FROST), 1), st(Titans.CORES.get(Element.TIDE), 1), st(Titans.CORES.get(Element.STORM), 1),
                            st(Titans.CORES.get(Element.MAGMA), 1))
                    .h("find", "Finding the shrines", "Die Schreine finden")
                    .p("find.biomes",
                            "Frost: snowy plains, groves, snowy slopes, ice spikes, frozen peaks.\n\nTide: on warm and temperate sea coasts, half in the water.\n\nStorm: on high ground in the highlands: mountain peaks, windswept hills, forests and savannas, meadows, savanna plateaus, cherry groves.\n\nMagma: in the Nether, out on the lava sea of the nether wastes.",
                            "Frost: verschneite Ebenen, Haine, verschneite Hänge, Eiszapfentundra, gefrorene Gipfel.\n\nGezeiten: an warmen und gemäßigten Meeresküsten, halb im Wasser.\n\nSturm: auf Anhöhen im Hochland: Berggipfel, windgepeitschte Hügel, Wälder und Savannen, Wiesen, Savannenhochebenen, Kirschhaine.\n\nMagma: im Nether, draußen auf dem Lavasee der Netherödnis.")
                    .p("find.rare",
                            "Shrines are rare: at most one in every 400 by 400 blocks, and only where the biome fits.",
                            "Schreine sind selten: höchstens einer pro 400 mal 400 Blöcke, und nur wo das Biom passt.")
                    .tip("find.maps",
                            "The easy way: a Titansmith sells a map to the nearest shrine for 2 %s and a compass. Frost and Storm maps from level 3 (Journeyman), Tide and Magma maps from level 4 (Expert).",
                            "Der einfache Weg: Ein Titanenschmied verkauft dir eine Karte zum nächsten Schrein für 2 %s und einen Kompass. Frost- und Sturmkarten ab Stufe 3 (Geselle), Gezeiten- und Magmakarten ab Stufe 4 (Experte).",
                            i(coin(CoinTier.GOLD)))
                    .tip("find.existing",
                            "Installed the mod in a world you already played? Shrines are also built into land you explored before, at the same spots as in a new world. Where you built something, they move to a free spot nearby instead.",
                            "Die Mod in einer schon gespielten Welt installiert? Schreine entstehen auch in Land, das du schon erkundet hast, an denselben Stellen wie in einer neuen Welt. Wo du etwas gebaut hast, weichen sie auf einen freien Platz in der Nähe aus.")
                    .h("summon", "Summoning", "Beschwören")
                    .p("summon.text",
                            "Craft the matching Elemental Sigil and use it on the altar in the middle of the shrine. After a short ritual the titan awakens.",
                            "Stell das passende Elementarsiegel her und benutze es am Altar in der Mitte des Schreins. Nach einem kurzen Ritual erwacht der Titan.")
                    .craft("frost_sigil")
                    .craft("tide_sigil")
                    .craft("storm_sigil")
                    .craft("magma_sigil")
                    .tip("summon.cooldown",
                            "Each altar rests for 10 minutes after a summon. A Titansmith at level 5 (Master) also sells sigils.",
                            "Jeder Altar ruht nach einer Beschwörung 10 Minuten. Ein Titanenschmied auf Stufe 5 (Meister) verkauft auch Siegel.")
                    .anchor("titan_fight")
                    .h("fight", "The fight", "Der Kampf")
                    .tip("fight.rules",
                            "Your first boss fight? Read the Boss Fights chapter first. It explains warning zones, exhaustion and what bosses do against tricks.",
                            "Dein erster Bosskampf? Lies vorher das Kapitel Bosskämpfe. Es erklärt Warnzonen, Erschöpfung und was Bosse gegen Tricks unternehmen.")
                    .p("fight.text",
                            "%s 400, %s 450, %s 500 and %s 600 health. At two thirds and at one third of its health each titan evolves and unlocks new attacks, ending with an ultimate.",
                            "%s 400, %s 450, %s 500 und %s 600 Lebenspunkte. Bei zwei Dritteln und bei einem Drittel seiner Lebenspunkte entwickelt sich jeder Titan weiter und setzt neue Angriffe ein, zuletzt einen Ultimate-Angriff.",
                            e(Titans.FROST_TITAN), e(Titans.TIDE_TITAN), e(Titans.STORM_TITAN), e(Titans.MAGMA_TITAN))
                    .p("fight.loot",
                            "Loot: its core, %s (3 to 5) and coins.",
                            "Beute: sein Kern, %s (3 bis 5) und Münzen.",
                            i(Titans.TITAN_SHARD))
                    .tip("fight.weak",
                            "Weak to (1.5x damage):\n%s: Magma weapons, resists Frost\n%s: Storm weapons, resists Tide\n%s: Tide weapons, resists Storm\n%s: Frost weapons, resists Magma",
                            "Schwach gegen (1,5-facher Schaden):\n%s: Magmawaffen, widersteht Frost\n%s: Sturmwaffen, widersteht Gezeiten\n%s: Gezeitenwaffen, widersteht Sturm\n%s: Frostwaffen, widersteht Magma",
                            e(Titans.FROST_TITAN), e(Titans.TIDE_TITAN), e(Titans.STORM_TITAN), e(Titans.MAGMA_TITAN))
                    .anchor("titan_armor")
                    .h("armor", "Titan armor", "Titanenrüstung")
                    .p("armor.forge",
                            "Build a %s. Put a netherite armor piece in it together with one titan core and four shards (%s). The piece keeps its enchantments and name and takes on the core's element.",
                            "Bau eine %s. Leg ein Netherit-Rüstungsteil zusammen mit einem Titanenkern und vier Splittern (%s) hinein. Das Teil behält Verzauberungen und Namen und nimmt das Element des Kerns an.",
                            i(Titans.TITAN_FORGE), i(Titans.TITAN_SHARD))
                    .craft("titan_forge")
                    .station(Titans.TITAN_FORGE, () -> Titans.FORGE, () -> Items.NETHERITE_CHESTPLATE,
                            List.of(st(Titans.CORES.get(Element.FROST), 1), st(Titans.TITAN_SHARD, 4)), Titans.CHESTPLATE)
                    .p("armor.levels",
                            "Wearing all four pieces, an element on one piece gives level I, on two or more pieces level II.",
                            "Trägst du alle vier Teile, gibt ein Element auf einem Teil Stufe I, auf zwei oder mehr Teilen Stufe II.")
                    .p("armor.elements",
                            "Frost: no freezing, frost walking; attackers are slowed (II: frozen).\n\nTide: water breathing, fast swimming (II: dolphin's grace, night vision underwater).\n\nStorm: speed (II: lightning strikes your attackers).\n\nMagma: fire immunity (II: walk on lava, attackers burn).",
                            "Frost: kein Erfrieren, Frostläufer; Angreifer werden verlangsamt (II: eingefroren).\n\nGezeiten: Unterwasseratmung, schnelles Schwimmen (II: Gunst des Delfins, Nachtsicht unter Wasser).\n\nSturm: Tempo (II: Blitze treffen deine Angreifer).\n\nMagma: Feuerimmunität (II: über Lava laufen, Angreifer brennen).")
                    .anchor("titan_stages")
                    .p("armor.stages",
                            "Set stage IV, Titan Stride: while you sprint, each jump lands with a shockwave of your elements (2 damage and each element's touch within 3 blocks, once a second); the tide pushes monsters away flat along the ground, and bosses take only its damage. Set stage V, Primal Force: %s strikes with all your elements at once, 8 damage within 6 blocks, with each element's touch, the tide's push flat along the ground and never on a boss (every 45 s).",
                            "Set-Stufe IV, Titanenschritt: Während du sprintest, landet jeder Sprung mit einer Druckwelle deiner Elemente (2 Schaden und die Wirkung jedes Elements im Umkreis von 3 Blöcken, einmal pro Sekunde); die Gezeiten stoßen Monster flach über den Boden weg, und Bosse nehmen nur den Schaden. Set-Stufe V, Urgewalt: %s schlägt mit all deinen Elementen zugleich zu, 8 Schaden im Umkreis von 6 Blöcken, mit der Wirkung jedes Elements, der Stoß der Gezeiten flach über den Boden und nie gegen einen Boss (alle 45 s).",
                            TOGGLE)
                    .tip("armor.reinfuse",
                            "Want a different element? Put a Titan piece back in the forge with another core and 2 shards.",
                            "Lieber ein anderes Element? Leg ein Titanenteil mit einem anderen Kern und 2 Splittern zurück in die Schmiede.")
                    .tip("armor.save",
                            "Keep spare cores: the Ascendant armor later needs two cores of every element.",
                            "Heb übrige Kerne auf: Die Aufgestiegene Rüstung braucht später zwei Kerne jedes Elements.")
                    .build(),

            // ------------------------------------------------------------------ dragon
            chapter("dragon", Empire.DRAGON_HEART, "The Ender Dragon", "Der Enderdrache")
                    .anchor("dragon")
                    .p("heart",
                            "When the %s dies, every player within 200 blocks receives a %s. You need Dragon Hearts to find the Star Gate and to wake the Ender Colossus.",
                            "Wenn der %s stirbt, bekommt jeder Spieler im Umkreis von 200 Blöcken ein %s. Drachenherzen brauchst du, um das Sternentor zu finden und den Ender-Koloss zu wecken.",
                            e(() -> EntityType.ENDER_DRAGON), i(Empire.DRAGON_HEART))
                    .items(st(Empire.DRAGON_HEART, 1))
                    .p("more",
                            "Need more hearts? Place four End Crystals on the exit portal to respawn the dragon. Every fight gives another heart.",
                            "Mehr Herzen nötig? Stell vier Endkristalle auf das Ausgangsportal, um den Drachen neu zu beschwören. Jeder Kampf bringt ein weiteres Herz.")
                    .items(st(() -> Items.END_CRYSTAL, 4))
                    .tip("before",
                            "Killed the dragon before you installed this mod? Respawn it once to get your first heart.",
                            "Den Drachen schon vor dieser Mod besiegt? Beschwöre ihn einmal neu, um dein erstes Herz zu bekommen.")
                    .p("count",
                            "You need at least 4 hearts: one for the Star Compass and one for each Ender Colossus you summon. Three Colossus fights give all the cores you need.",
                            "Du brauchst mindestens 4 Herzen: eines für den Sternenkompass und eines für jede Beschwörung des Ender-Kolosses. Drei Kämpfe gegen den Koloss bringen alle Kerne, die du brauchst.")
                    .h("head", "A Dragon Head", "Ein Drachenkopf")
                    .p("head.text",
                            "Also bring a %s from an End ship (Relic Dealers sell them too). It goes on the Star Gate's pedestal.",
                            "Bring außerdem einen %s von einem Endschiff mit (Reliquienhändler verkaufen sie auch). Er kommt auf das Podest des Sternentors.",
                            i(() -> Items.DRAGON_HEAD))
                    .build(),

            // ------------------------------------------------------------------ empire
            chapter("empire", Empire.IMPERIAL_SEAL, "Lost Ender Empire", "Das Ender-Imperium")
                    .anchor("empire")
                    .p("intro",
                            "On the outer End islands (End highlands and midlands, past the gateway) lies the Ruined Capital, a broken city of purpur.",
                            "Auf den äußeren Endinseln (End-Hochland und -Mittelland, hinter dem Transitportal) liegt die verfallene Hauptstadt, eine zerbrochene Stadt aus Purpur.")
                    .p("capital.map",
                            "Capitals are rare: a master Titansmith sells a map to the nearest one. Its throne hall stands north of the plaza with the Pylon of the Throne; the vault lies beneath the treasury.",
                            "Hauptstädte sind selten: Ein Titanenschmied auf Meisterstufe verkauft eine Karte zur nächsten. Ihre Thronhalle steht nördlich des Platzes mit dem Pylon des Throns; das Gewölbe liegt unter der Schatzkammer.")
                    .h("sentinels", "Sentinel Constructs", "Wächterkonstrukte")
                    .p("sentinels.text",
                            "Every %s guarding the city has 300 health. Defeat them for %s and %s.",
                            "Jedes %s, das die Stadt bewacht, hat 300 Lebenspunkte. Beute: %s und %s.",
                            e(Empire.SENTINEL), i(Empire.IMPERIAL_PLATING), i(Empire.ENDER_GEAR))
                    .items(st(Empire.IMPERIAL_PLATING, 1), st(Empire.ENDER_GEAR, 1))
                    .tip("sentinels.weak", "Weak to: Storm weapons (1.5x damage).", "Schwach gegen: Sturmwaffen (1,5-facher Schaden).")
                    .h("pylons", "Restoring the pylons", "Die Pylonen wiederherstellen")
                    .p("pylons.text",
                            "Three pylons (%s) stand in the city. You can't touch one while a Sentinel is within 24 blocks. Right-click a pylon while carrying 4 × %s, 16 Purpur Blocks and 3,000 coins (your bank balance counts).",
                            "In der Stadt stehen drei Pylonen (%s). Solange ein Wächter näher als 24 Blöcke ist, kannst du sie nicht berühren. Rechtsklicke einen Pylon und hab dabei: 4 × %s, 16 Purpurblöcke und 3.000 Münzen (dein Bankguthaben zählt mit).",
                            i(Empire.PYLON), i(Empire.IMPERIAL_PLATING))
                    .items(st(Empire.IMPERIAL_PLATING, 4), st(() -> Items.PURPUR_BLOCK, 16), st(coin(CoinTier.TITAN), 3))
                    .p("pylons.rewards",
                            "Each pylon gives something else:\n\nPylon of Craft: drops an Imperial Forge.\n\nPylon of Trade: an Ender Merchant appears.\n\nPylon of the Throne: the barrier to the throne hall falls.",
                            "Jeder Pylon belohnt dich anders:\n\nPylon der Schmiede: lässt eine Imperiale Schmiede fallen.\n\nPylon des Handels: ein Ender-Händler erscheint.\n\nPylon des Throns: die Barriere zur Thronhalle fällt.")
                    .anchor("colossus")
                    .h("colossus", "The Ender Colossus", "Der Ender-Koloss")
                    .p("colossus.text",
                            "Use a %s on the empty throne in the throne hall to wake the %s (900 health).",
                            "Benutze ein %s am leeren Thron in der Thronhalle, um den %s (900 Lebenspunkte) zu wecken.",
                            i(Empire.DRAGON_HEART), e(Empire.COLOSSUS))
                    .p("colossus.loot",
                            "Loot: %s, %s, Imperial Plating, Ender Gears and coins.",
                            "Beute: %s, %s, Imperiale Panzerplatten, Enderzahnräder und Münzen.",
                            i(Empire.COLOSSUS_CORE), i(Empire.IMPERIAL_SEAL))
                    .tip("colossus.weak", "Weak to: Storm weapons (1.5x damage).", "Schwach gegen: Sturmwaffen (1,5-facher Schaden).")
                    .tip("colossus.seal",
                            "Keep your %s! It opens the Star Gate and you need it again for the Ascension Altar.",
                            "Behalte dein %s! Es öffnet das Sternentor, und du brauchst es noch einmal für den Aufstiegsaltar.",
                            i(Empire.IMPERIAL_SEAL))
                    .anchor("imperial_armor")
                    .h("armor", "Imperial armor", "Imperiale Rüstung")
                    .p("armor.text",
                            "%s: upgrade each Titan piece here. The chestplate also needs a Colossus Core.",
                            "%s: Hier wertest du jedes Titanenteil auf. Der Harnisch braucht zusätzlich einen Kolosskern.",
                            i(Empire.IMPERIAL_FORGE))
                    .station(Empire.IMPERIAL_FORGE, () -> Empire.FORGE, Titans.HELMET,
                            List.of(st(Empire.IMPERIAL_PLATING, 4), st(Empire.ENDER_GEAR, 2)), Empire.HELMET)
                    .station(Empire.IMPERIAL_FORGE, () -> Empire.FORGE, Titans.CHESTPLATE,
                            List.of(st(Empire.IMPERIAL_PLATING, 6), st(Empire.ENDER_GEAR, 3), st(Empire.COLOSSUS_CORE, 1)), Empire.CHESTPLATE)
                    .p("armor.craft",
                            "Lost the forge from the pylon? You can craft another:",
                            "Die Schmiede vom Pylon verloren? Du kannst eine neue herstellen:")
                    .craft("imperial_forge")
                    .p("armor.set",
                            "Full set: %s makes you blink to where you look, endermen stay calm, and you get +1 reach.",
                            "Volles Set: %s lässt dich dorthin springen, wohin du schaust, Endermen bleiben ruhig, und du bekommst +1 Reichweite.",
                            ABILITY)
                    .anchor("imperial_stages")
                    .p("armor.stages",
                            "Set stage IV, Afterimage: each blink leaves an Ender image where it started, at most one every 5 s; monsters within 16 blocks, a boss's minions too, chase it instead of you for 3 s (bosses, the Wither and the Ender Dragon among them, are not fooled). Set stage V, Imperial Command: %s calls two allied sentinel constructs that fight at your side for 20 s (every 90 s).",
                            "Set-Stufe IV, Nachbild: Jeder Blink hinterlässt ein Enderbild, wo er begann, höchstens eines alle 5 s; Monster im Umkreis von 16 Blöcken, auch die Schergen eines Bosses, jagen es 3 s lang statt dich (Bosse, auch der Wither und der Enderdrache, fallen nicht darauf herein). Set-Stufe V, Kaiserlicher Befehl: %s ruft zwei verbündete Wächterkonstrukte, die 20 s lang an deiner Seite kämpfen (alle 90 s).",
                            TOGGLE)
                    .build(),

            // ------------------------------------------------------------------ star gate
            chapter("stargate", Stars.STAR_COMPASS, "The Star Gate", "Das Sternentor")
                    .anchor("stargate")
                    .p("intro",
                            "Somewhere on the outer End islands stands a Star Gate: a dark ring with a pedestal in front of it.",
                            "Irgendwo auf den äußeren Endinseln steht ein Sternentor: ein dunkler Ring mit einem Podest davor.")
                    .h("compass", "The Star Compass", "Der Sternenkompass")
                    .p("compass.text",
                            "Craft a %s and use it in the End. It tells you the direction and distance to the nearest gate.",
                            "Stell einen %s her und benutze ihn im End. Er zeigt dir Richtung und Entfernung zum nächsten Tor.",
                            i(Stars.STAR_COMPASS))
                    .craft("star_compass")
                    .h("open", "Opening the gate", "Das Tor öffnen")
                    .p("open.steps",
                            "1. Use a %s on the %s.\n\n2. Use your %s on the pedestal. It is not used up.\n\n3. The portal opens: step in.",
                            "1. Benutze einen %s am %s.\n\n2. Benutze dein %s am Podest. Es wird nicht verbraucht.\n\n3. Das Portal öffnet sich: Tritt hinein.",
                            i(() -> Items.DRAGON_HEAD), i(Stars.STAR_GATE_PEDESTAL), i(Empire.IMPERIAL_SEAL))
                    .p("open.back",
                            "You arrive in the Fallen Stars next to a small return portal. Walk into it to go back to where you left.",
                            "Du kommst in den Gefallenen Sternen neben einem kleinen Rückportal an. Geh hinein, um dorthin zurückzukehren, wo du aufgebrochen bist.")
                    .build(),

            // ------------------------------------------------------------------ fallen stars
            chapter("stars", Stars.STAR_CORE, "The Fallen Stars", "Gefallene Sterne")
                    .anchor("celestials")
                    .p("intro",
                            "A cratered plain of starstone over an endless void, pierced here and there by chasms that fall into it, under a sky full of nebulae.",
                            "Eine zerkraterte Ebene aus Sternstein über einer endlosen Leere, hier und da von Schlünden durchbohrt, die in sie hinabstürzen, unter einem Himmel voller Nebel.")
                    .tip("danger",
                            "Mind your step: the sanctums float high over the plain, and a fall from them is a long fall to the plain. Each has a stair of floating stepping stones down to it. The chasms in the plain open into the void: until you have defeated the %s, it kills you.",
                            "Pass auf, wohin du trittst: Die Heiligtümer schweben hoch über der Ebene, und von ihnen fällt man tief bis auf die Ebene. Jedes hat eine Treppe aus schwebenden Trittsteinen zu ihr hinab. Die Schlünde in der Ebene öffnen sich in die Leere: Bis du den %s besiegt hast, tötet sie dich.",
                            e(Stars.HERALD))
                    .h("stardust", "Stardust", "Sternenstaub")
                    .p("stardust.text",
                            "Mine %s in the starstone to get %s. You need 16 to summon each Celestial.",
                            "Bau %s im Sternstein ab, um %s zu bekommen. Du brauchst 16 für jede Beschwörung.",
                            i(Stars.STARDUST_ORE), i(Stars.STARDUST))
                    .items(st(Stars.STARDUST_ORE, 1), st(Stars.STARDUST, 16))
                    .h("celestials", "The Celestials", "Die Himmlischen")
                    .p("celestials.text",
                            "Three sanctums float high over the plain, each with an altar; climb up their stairs of stepping stones. Use 16 Stardust on an altar to summon its Celestial:\n\n%s: 1,550 health\n%s: 1,400 health\n%s: 1,600 health, only after the other two.",
                            "Hoch über der Ebene schweben drei Heiligtümer mit je einem Altar; ihre Treppen aus Trittsteinen führen hinauf. Benutze 16 Sternenstaub an einem Altar, um seinen Himmlischen zu beschwören:\n\n%s: 1.550 Lebenspunkte\n%s: 1.400 Lebenspunkte\n%s: 1.600 Lebenspunkte, erst nach den anderen beiden.",
                            e(Stars.SERAPH), e(Stars.LEVIATHAN), e(Stars.HERALD))
                    .anchor("herald")
                    .p("celestials.loot",
                            "Loot: a %s, 8 to 16 Stardust and coins. Each altar can be used again after 10 minutes.",
                            "Beute: ein %s, 8 bis 16 Sternenstaub und Münzen. Jeder Altar ist nach 10 Minuten wieder bereit.",
                            i(Stars.DORMANT_STAR_CORE))
                    .tip("celestials.weak", "Weak to: Imperial weapons, all three of them (1.5x damage).",
                            "Schwach gegen: Imperiale Waffen, alle drei (1,5-facher Schaden).")
                    .anchor("stellar_armor")
                    .h("armor", "Stellar armor", "Stellare Rüstung")
                    .p("armor.altar",
                            "Build a %s in the Overworld. It only works at night under open sky. A Dormant Star Core placed inside charges into a %s.",
                            "Bau einen %s in der Oberwelt. Er funktioniert nur nachts unter offenem Himmel. Ein ruhender Sternkern darin lädt sich zu einem %s auf.",
                            i(Stars.SKY_ALTAR), i(Stars.STAR_CORE))
                    .craft("sky_altar")
                    .station(Stars.SKY_ALTAR, () -> Stars.SKY_ALTAR_TYPE, Stars.DORMANT_STAR_CORE, List.of(), Stars.STAR_CORE)
                    .p("armor.upgrade",
                            "Then upgrade each Imperial piece with a Star Core and 16 Stardust (the chestplate needs 24).",
                            "Danach wertest du jedes imperiale Teil mit einem Sternkern und 16 Sternenstaub auf (der Harnisch braucht 24).")
                    .station(Stars.SKY_ALTAR, () -> Stars.SKY_ALTAR_TYPE, Empire.HELMET,
                            List.of(st(Stars.STAR_CORE, 1), st(Stars.STARDUST, 16)), Stars.HELMET)
                    .p("armor.set",
                            "Full set: you glide down gently instead of falling (sneak to drop faster), regenerate under the night sky and have night vision (switch it with %s).",
                            "Volles Set: Du gleitest sanft hinab statt zu fallen (schleichen, um schneller zu fallen), regenerierst unter dem Nachthimmel und hast Nachtsicht (umschalten mit %s).",
                            TOGGLE)
                    .anchor("stellar_stages")
                    .p("armor.stages",
                            "Set stage IV, Daylight Stars: the falling stars strike your attackers by day too, half as often (every 4 s at most), and as at night only under open sky. Set stage V, Supernova: %s sets off a ring of starlight, 6 damage within 6 blocks, and monsters in it are blinded for 3 s (not bosses; every 40 s).",
                            "Set-Stufe IV, Taghelle Sterne: Die Sternschnuppen treffen deine Angreifer auch am Tag, halb so oft (höchstens alle 4 s), und wie nachts nur unter offenem Himmel. Set-Stufe V, Supernova: %s löst einen Ring aus Sternenlicht aus, 6 Schaden im Umkreis von 6 Blöcken, und Monster darin sind 3 s lang geblendet (keine Bosse; alle 40 s).",
                            ABILITY)
                    .tip("armor.cores",
                            "You need 10 Star Cores in total: 4 for Stellar armor, 4 for Ascendant armor and 2 for the Ascension Altar.",
                            "Insgesamt brauchst du 10 Sternkerne: 4 für die Stellare Rüstung, 4 für die Aufgestiegene Rüstung und 2 für den Aufstiegsaltar.")
                    .build(),

            // ------------------------------------------------------------------ abyss
            chapter("abyss", Abyss.VOID_ESSENCE, "The Abyss", "Der Abgrund")
                    .anchor("abyss")
                    .p("enter",
                            "Once you have defeated the Sun Herald, leap into one of the chasms that pierce the plain of the Fallen Stars down to the void. Instead of dying, you fall into the Abyss.",
                            "Sobald du den Sonnenherold besiegt hast, spring in einen der Schlünde, die die Ebene der Gefallenen Sterne bis in die Leere durchbohren. Statt zu sterben, fällst du in den Abgrund.")
                    .tip("prepare",
                            "Bring Ender Pearls and Stardust. Together with Void Essence they make Ascension Pearls, which take you back to your spawn point from anywhere.",
                            "Nimm Enderperlen und Sternenstaub mit. Zusammen mit Leerenessenz ergeben sie Aufstiegsperlen, die dich von überall zu deinem Spawnpunkt zurückbringen.")
                    .craft("ascension_pearl")
                    .h("ground", "Crumbling ground", "Bröckelnder Boden")
                    .p("ground.text",
                            "%s cracks under your feet and falls away. The deeper you are, the faster it crumbles. Broken stone grows back after a minute. Keep moving!",
                            "%s bekommt unter deinen Füßen Risse und bricht weg. Je tiefer du bist, desto schneller bröckelt er. Zerbrochener Stein wächst nach einer Minute nach. Bleib in Bewegung!",
                            i(Abyss.ABYSSAL_STONE))
                    .h("essence", "Void Essence", "Leerenessenz")
                    .p("essence.text",
                            "%s glows in the stone, most of it deep down. A %s sometimes drops %s too.",
                            "%s leuchtet im Gestein, am meisten in der Tiefe. Ein %s lässt manchmal auch %s fallen.",
                            i(Abyss.VOID_ESSENCE_ORE), e(Abyss.VOID_WRAITH), i(Abyss.VOID_ESSENCE))
                    .items(st(Abyss.VOID_ESSENCE_ORE, 1), st(Abyss.VOID_ESSENCE, 1))
                    .anchor("sovereign")
                    .h("sovereign", "The Void Sovereign", "Der Leerenherrscher")
                    .p("sovereign.citadel",
                            "Somewhere in the Abyss, in a hall carved into the deep rock at about height 16, stands the Abyss Citadel. Its throne floor is the best place to fight the Sovereign: wide, solid and far from any edge. The beacon works anywhere below height 40, so the citadel is a choice, not a must.",
                            "Irgendwo im Abgrund, in einer Halle tief im Gestein auf etwa Höhe 16, steht die Abgrundzitadelle. Ihr Thronboden ist der beste Ort für den Kampf gegen den Herrscher: weit, fest und fern jeder Kante. Das Leuchtfeuer wirkt überall unterhalb von Höhe 40, die Zitadelle ist also eine Wahl, kein Muss.")
                    .p("sovereign.text",
                            "Craft an %s and use it below height 40 to call the %s. It has 3,000 health and three stages, calls wraiths and makes the ground collapse under you.",
                            "Stell ein %s her und benutze es unterhalb von Höhe 40, um den %s zu rufen. Er hat 3.000 Lebenspunkte und drei Stufen, ruft Geister herbei und lässt den Boden unter dir einstürzen.",
                            i(Abyss.ABYSSAL_BEACON), e(Abyss.VOID_SOVEREIGN))
                    .craft("abyssal_beacon")
                    .p("sovereign.loot",
                            "Loot: the %s, 12 to 24 Void Essence and coins.",
                            "Beute: das %s, 12 bis 24 Leerenessenz und Münzen.",
                            i(Abyss.VOID_HEART))
                    .tip("sovereign.weak", "Weak to: Stellar weapons (1.5x damage).", "Schwach gegen: Stellare Waffen (1,5-facher Schaden).")
                    .anchor("void_armor")
                    .h("armor", "Void armor", "Leerenrüstung")
                    .p("armor.text",
                            "Build a %s and upgrade each Stellar piece with 8 Void Essence and 8 Stardust (the chestplate needs 12 essence).",
                            "Bau einen %s und werte jedes stellare Teil mit 8 Leerenessenz und 8 Sternenstaub auf (der Harnisch braucht 12 Essenz).",
                            i(Abyss.VOID_INFUSER))
                    .craft("void_infuser")
                    .station(Abyss.VOID_INFUSER, () -> Abyss.INFUSER, Stars.HELMET,
                            List.of(st(Abyss.VOID_ESSENCE, 8), st(Stars.STARDUST, 8)), Abyss.VOID_HELMET)
                    .p("armor.set",
                            "Full set: %s dashes you forward, you are immune to wither and darkness, get +2 hearts and +10%% speed, and the void can't kill you.",
                            "Volles Set: %s lässt dich nach vorne sprinten, du bist immun gegen Ausdörrung und Dunkelheit, bekommst +2 Herzen und +10 %% Tempo, und die Leere kann dich nicht töten.",
                            ABILITY)
                    .anchor("void_stages")
                    .p("armor.stages",
                            "Set stage IV, Void Rift: your dash leaves a rift where it started that pulls monsters in for 2 s (not bosses), at most one every 5 s. Set stage V, Void Shroud: instead of dying you become intangible for 3 s and come back with 30%% of your max health, once every 5 minutes (not against /kill or the void; costs that pass every defense, such as starvation, still reach you while you are intangible).",
                            "Set-Stufe IV, Leerenriss: Dein Sprint hinterlässt dort, wo er begann, einen Riss, der 2 s lang Monster hineinzieht (keine Bosse), höchstens einer alle 5 s. Set-Stufe V, Leerenschleier: Statt zu sterben, wirst du 3 s lang unverwundbar und kommst mit 30 %% deiner maximalen Lebenspunkte davon, einmal alle 5 Minuten (nicht gegen /kill oder die Leere; Kosten, die jeden Schutz durchdringen, wie Verhungern, treffen dich auch dann).")
                    .build(),

            // ------------------------------------------------------------------ the First Ascendant (B3b)
            // Decision J: "ascendant_finale", as "ascendant" is the armor's chapter and a key naming the Zenith would fall
            // under AscendantTextTests' list. Numbers from the code: the roster's radius (TrialStart), the thresholds
            // (CelestialBoss.stagesOf), the islands (ZenithArena.ISLANDS), his growth (FirstAscendant.GIANT_SCALE), Shadow
            // Echo's charges (AscendedMoves.ECHO_CHARGES), the Last Ascension (FinaleMotion.ZENITH_HEIGHT, LastAscension,
            // RealmSeal), the rescue line (ZenithArena.RESCUE_BELOW), his health (FirstAscendant.BASE_HEALTH, set by the bench).
            // FinaleCodexTests.finaleChapter checks them. German: the
            // realms by his stage names, "Reichssiegel" by the seal's name, "erschöpft" and "Ultimate-Angriff" as Boss Fights has them.
            chapter("ascendant_finale", Ascendant.ZENITH_SIGIL, "The First Ascendant", "Der Erste Aufgestiegene")
                    .anchor("zenith")
                    .p("intro",
                            "Before the Empire, before the stars fell, one knight climbed past the sky and took the four realms as his crown: the First Ascendant. He waits on the Zenith's throne for whoever would follow him, the last boss of the ladder: four realms, then his ascended form.",
                            "Vor dem Imperium, bevor die Sterne fielen, stieg ein Ritter über den Himmel hinaus und nahm die vier Reiche als seine Krone: der Erste Aufgestiegene. Als letzter Boss der Leiter wartet er auf dem Thron des Zenits auf jeden, der ihm folgen will: vier Reiche, dann seine aufgestiegene Gestalt.")
                    .tip("health",
                            "He has 4,200 health: 15%% of it for each of his four realms, the last 40%% for his ascended form.",
                            "Er hat 4.200 Lebenspunkte: 15 %% davon für jedes seiner vier Reiche, die letzten 40 %% für seine aufgestiegene Gestalt.")
                    .h("ascent", "The ascent", "Der Weg zum Zenit")
                    .p("ascent.text",
                            "Craft a %s and use it on the %s once you have defeated the Void Sovereign. You and every player within 8 blocks of the altar who has beaten the Sovereign too ascend to a throne of your own; anyone else nearby stays behind and is told why. Each ascent takes one sigil, and from tier II on also the tier's cost, as for any summon (sneak and right-click the altar to choose the tier). A right-click without the sigil opens the altar as before.",
                            "Stell ein %s her und benutze es am %s, sobald du den Leerenherrscher besiegt hast. Du und jeder Spieler im Umkreis von 8 Blöcken um den Altar steigt zu einem eigenen Thron auf, sofern er den Herrscher ebenfalls besiegt hat; wer sonst in der Nähe ist, bleibt zurück und erfährt, warum. Jeder Aufstieg kostet ein Zenitsiegel und ab Stufe II zusätzlich die Kosten der Stufe, wie bei jeder Beschwörung (Schleichen und Rechtsklick am Altar wählt die Stufe). Ein Rechtsklick ohne Zenitsiegel öffnet den Altar wie bisher.",
                            i(Ascendant.ZENITH_SIGIL), i(Abyss.ASCENSION_ALTAR))
                    .craft("zenith_sigil")
                    .tip("ascent.death",
                            "As in the Trial, nothing is lost if you die: you keep everything and respawn beside the altar, out of this fight. If nobody is left on the Zenith, the fight is lost and its costs are spent. To give up, use the Return Beacon at the arena's south edge twice.",
                            "Wie in der Prüfung geht nichts verloren, wenn du stirbst: Du behältst alles und erscheinst wieder neben dem Altar, aus diesem Kampf ausgeschieden. Ist niemand mehr auf dem Zenit, ist der Kampf verloren, und seine Kosten sind verbraucht. Um aufzugeben, benutze das Rückkehrfeuer am Südrand der Arena zweimal.")
                    .h("sky", "The bound sky", "Der gebundene Himmel")
                    .p("sky.text",
                            "The Zenith is a broken throne platform of seven islands over the void, where nobody can build. Until his armor breaks he binds the sky: creative flight and elytra do not work there, but ender pearls and the Ender Blink do.",
                            "Der Zenit ist eine zerbrochene Thronplattform aus sieben Inseln über der Leere, auf der niemand bauen kann. Bis seine Rüstung bricht, bindet er den Himmel: Kreativflug und Elytren wirken dort nicht, Enderperlen und der Enderblink schon.")
                    .h("realms", "Four realms", "Vier Reiche")
                    .p("realms.text",
                            "He calls a realm at a time and changes it at 85, 70 and 55%% of his health.\n\nRealm of the Elements: his blade turns frost, tide, storm or magma; watch its colour (frost slows, tide throws you back, storm jumps between players, so spread out; magma leaves burning ground).\n\nRealm of the Ender: pylons rise and fire across the platform; hide behind the pillars, and break both end rods of a pylon to silence it.\n\nRealm of the Stars: he draws constellations on the floor; stand in the gaps between their lines.\n\nRealm of the Void: the outer ring cracks into void holes where the floor is marked, he pulls you in (sprint against it), and every blow leaves a shadow that strikes again: dodge twice.",
                            "Er ruft ein Reich nach dem anderen und wechselt es bei 85, 70 und 55 %% seiner Lebenspunkte.\n\nReich der Elemente: Seine Klinge wird zu Frost, Flut, Sturm oder Magma; achte auf ihre Farbe (Frost verlangsamt, Flut wirft dich zurück, Sturm springt zwischen Spielern über, also halt Abstand; Magma hinterlässt brennenden Boden).\n\nReich der Ender: Pylonen erheben sich und feuern über die Plattform; geh hinter den Säulen in Deckung und zerbrich beide Endstäbe eines Pylons, um ihn zum Schweigen zu bringen.\n\nReich der Sterne: Er zeichnet Sternbilder auf den Boden; stell dich in die Lücken zwischen ihren Linien.\n\nReich der Leere: Der äußere Ring bricht zu Löchern der Leere auf, wo der Boden markiert ist, er zieht dich heran (sprinte dagegen an), und jeder Schlag hinterlässt einen Schatten, der erneut zuschlägt: weich zweimal aus.")
                    .tip("realms.riposte",
                            "In every realm: when his blade glows white, hold back. Every blow struck at him then is answered.",
                            "In jedem Reich: Wenn seine Klinge weiß leuchtet, halt dich zurück. Jeder Schlag gegen ihn wird dann beantwortet.")
                    .h("break", "The break", "Der Bruch")
                    .p("break.text",
                            "At 40%% of his health his armor shatters: he rises, grows to three times his size and takes to the air in his ascended form. The seams between the seven islands break away (a player standing on one is moved to the nearest island's edge), and the sky is free: fly if you can, or leap between the islands, none farther than a jump from the next. Flying out past the Zenith's edge pushes you back, and no flier gets far beyond it or too high above the islands.",
                            "Bei 40 %% seiner Lebenspunkte zerbricht seine Rüstung: Er steigt auf, wächst auf das Dreifache seiner Größe und erhebt sich in seiner aufgestiegenen Gestalt in die Luft. Die Nähte zwischen den sieben Inseln brechen weg (wer auf einer steht, wird an den Rand der nächsten Insel versetzt), und der Himmel ist frei: Flieg, wenn du kannst, oder spring von Insel zu Insel, keine ist weiter als einen Sprung von der nächsten entfernt. Wer über den Rand des Zenits hinausfliegt, wird zurückgedrängt, und weit darüber hinaus oder zu hoch über die Inseln kommt niemand.")
                    .p("break.moves",
                            "Aloft he beats a gale from his wings that throws you far back, dives onto your island, striking a wide circle (leap to another), sweeps a beam in the four realms' colours across the islands behind a warning line, and casts each realm's move on the islands' scale. After his Shadow Echo his next three moves leave shadows. Hiding under the islands does not escape his gale or his grasp.",
                            "In der Luft entfacht er mit seinen Flügeln einen Windstoß, der dich weit zurückwirft, stürzt sich auf deine Insel und trifft einen weiten Kreis (spring auf eine andere), fegt einen Strahl in den Farben der vier Reiche hinter einer Warnlinie über die Inseln und wirkt die Kraft jedes Reichs im Maßstab der Inseln. Nach seinem Schattenecho hinterlassen seine nächsten drei Angriffe Schatten. Wer sich unter den Inseln versteckt, entgeht seinem Windstoß und seinem Griff nicht.")
                    .h("ultimate", "The Last Ascension", "Der Letzte Aufstieg")
                    .p("ultimate.text",
                            "His ultimate: he rises 20 blocks above the central island and charges for 8 seconds while four realm seals circle him 6 blocks out. Damage to him does not cut the charge short: break the seals with blows (fly up to them), arrows or other projectiles. Then a blast strikes everyone in the arena, twice in a row, and no shield stops it: each broken seal makes it a quarter weaker, and with all four broken it only throws you back. Afterwards he is exhausted, as after any ultimate.",
                            "Sein Ultimate-Angriff: Er steigt 20 Blöcke über die mittlere Insel und lädt sich 8 Sekunden lang auf, während vier Reichssiegel ihn in 6 Blöcken Abstand umkreisen. Schaden an ihm bricht die Aufladung nicht ab: Zerbrich die Siegel mit Schlägen (flieg zu ihnen hinauf), Pfeilen oder anderen Geschossen. Dann trifft eine Druckwelle jeden in der Arena, zweimal hintereinander, und kein Schild hält sie auf: Jedes zerbrochene Siegel schwächt sie um ein Viertel, und sind alle vier zerbrochen, wirft sie dich nur zurück. Danach ist er erschöpft, wie nach jedem Ultimate-Angriff.")
                    .h("rescue", "Falling", "Absturz")
                    .p("rescue.text",
                            "Fall more than 12 blocks below the floor and the Zenith brings you back onto the nearest safe floor near where you fell. It costs a fifth of your maximum health, but never your last point. Fliers who sink that far below the islands are rescued the same way.",
                            "Fällst du mehr als 12 Blöcke unter den Boden, bringt dich der Zenit auf den nächsten sicheren Boden nahe der Stelle zurück, an der du abgestürzt bist. Das kostet ein Fünftel deiner maximalen Lebenspunkte, aber nie deinen letzten Lebenspunkt. Wer fliegend so weit unter die Inseln sinkt, wird genauso gerettet.")
                    .h("loot", "Loot", "Beute")
                    .p("loot.text",
                            "Each player who fought him gets the %s, which with a Trial Star takes a piece of gear to stage V at the Ascension Altar, and coins. His Ascension tiers open with his first kill.",
                            "Beute für jeden, der gegen ihn gekämpft hat: der %s, der mit einem Prüfungsstern ein Ausrüstungsteil am Aufstiegsaltar auf Stufe V bringt, und Münzen. Seine Aufstiegsstufen öffnen sich mit deinem ersten Sieg über ihn.",
                            i(Ascendant.SPARK_OF_THE_FIRST))
                    .build(),

            // ------------------------------------------------------------------ ascendant
            chapter("ascendant", Abyss.ASC_CHESTPLATE, "Ascension", "Der Aufstieg")
                    .anchor("ascendant")
                    .p("intro",
                            "The final armor joins the power of every boss on the ladder.",
                            "Die letzte Rüstung vereint die Kraft aller Bosse der Leiter.")
                    .h("primordial", "Primordial Cores", "Urkerne")
                    .p("primordial.text",
                            "Craft a %s from one core of each element, a Colossus Core and Void Essence. One craft makes two, and you need four.",
                            "Stell einen %s aus je einem Kern jedes Elements, einem Kolosskern und Leerenessenz her. Ein Rezept ergibt zwei, und du brauchst vier.",
                            i(Abyss.PRIMORDIAL_CORE))
                    .craft("primordial_core")
                    .h("altar", "The Ascension Altar", "Der Aufstiegsaltar")
                    .craft("ascension_altar")
                    .p("altar.text",
                            "In the %s, combine each Void piece with a Primordial Core, a Star Core and 16 Void Essence. The chestplate takes the %s instead of the essence.",
                            "Im %s verbindest du jedes Leerenteil mit einem Urkern, einem Sternkern und 16 Leerenessenz. Der Harnisch braucht statt der Essenz das %s.",
                            i(Abyss.ASCENSION_ALTAR), i(Abyss.VOID_HEART))
                    .station(Abyss.ASCENSION_ALTAR, () -> Abyss.ASCENSION, Abyss.VOID_HELMET,
                            List.of(st(Abyss.PRIMORDIAL_CORE, 1), st(Stars.STAR_CORE, 1), st(Abyss.VOID_ESSENCE, 16)), Abyss.ASC_HELMET)
                    .station(Abyss.ASCENSION_ALTAR, () -> Abyss.ASCENSION, Abyss.VOID_CHESTPLATE,
                            List.of(st(Abyss.PRIMORDIAL_CORE, 1), st(Stars.STAR_CORE, 1), st(Abyss.VOID_HEART, 1)), Abyss.ASC_CHESTPLATE)
                    .h("list", "Shopping list", "Einkaufsliste")
                    .p("list.text",
                            "For all four pieces:",
                            "Für alle vier Teile:")
                    .items(st(Abyss.PRIMORDIAL_CORE, 4), st(Stars.STAR_CORE, 4), st(Abyss.VOID_HEART, 1), st(Abyss.VOID_ESSENCE, 48))
                    .p("list.altar",
                            "Plus, for the altar: 2 Star Cores, your Imperial Seal, 2 netherite blocks and 4 crying obsidian.",
                            "Dazu für den Altar: 2 Sternkerne, dein Imperiales Siegel, 2 Netheritblöcke und 4 weinender Obsidian.")
                    .h("powers", "Powers", "Kräfte")
                    .p("powers.text",
                            "Creative flight, +10 hearts, +6 attack damage, +25%% speed, +2 reach, faster mining.\n\nImmune to fire, lava, falling, drowning, freezing, wither and the void.\n\nNever hungry, constant Regeneration II, unbreakable.\n\nAll four titan elements at level II.",
                            "Kreativflug, +10 Herzen, +6 Angriffsschaden, +25 %% Tempo, +2 Reichweite, schnelleres Abbauen.\n\nImmun gegen Feuer, Lava, Fallschaden, Ertrinken, Erfrieren, Ausdörrung und die Leere.\n\nNie hungrig, dauerhaft Regeneration II, unzerbrechlich.\n\nAlle vier Titanenelemente auf Stufe II.")
                    .p("powers.keys",
                            "%s: Ender Blink\nSneak + %s: Void Dash\n%s: night vision",
                            "%s: Enderblink\nSchleichen + %s: Leerensprint\n%s: Nachtsicht",
                            ABILITY, ABILITY, TOGGLE)
                    .anchor("ascendant_stages")
                    .p("powers.stages",
                            "Set stage IV, Crown: other players within 8 blocks of you deal +10%% damage (a gold spark marks a boosted hit). Set stage V, Four Seals: four realm seals orbit you; each takes one hit dealt by someone else (an attacker's blow or projectile, or a boss's attack up to the most a single boss hit may take from you) and comes back 30 s after. Falls, fire, poison and your own damage pass through them. The lower sets' own stage IV and V powers are theirs alone.",
                            "Set-Stufe IV, Krone: Andere Spieler im Umkreis von 8 Blöcken um dich verursachen +10 %% Schaden (ein goldener Funke zeigt einen verstärkten Treffer). Set-Stufe V, Vier Siegel: Vier Reichssiegel umkreisen dich; jedes fängt einen Treffer eines anderen ab (den Schlag oder das Geschoss eines Angreifers, den Angriff eines Bosses höchstens so weit, wie die Schutzregel gegen tödliche Einzeltreffer zulässt) und kehrt 30 s danach zurück. Stürze, Feuer, Gift und dein eigener Schaden gehen durch sie hindurch. Die eigenen Kräfte der niedrigeren Sets auf Stufe IV und V gelten nur für diese Sets.")
                    .build(),

            // ------------------------------------------------------------------ armor evolution
            chapter("evolution", Stars.HELMET, "Armor Evolution", "Rüstungsentwicklung")
                    .p("intro",
                            "Every piece of Celestial armor grows with you through five stages. Each stage adds armor and toughness, new parts appear on the armor (at stage V some of them glow), and a full set's ability gets stronger. Two pieces of a set already bring a small bonus.\n\nStages IV and V add a stage ward on top: every piece at stage IV takes 2%% off incoming damage, at stage V 4%% (a full set 8%% / 16%%). It works past the game's armor cap of 30, which every full set reaches by stage III, so the armor that stages IV and V add counts only in mixed sets. Costs that pass every defense, such as starvation and the Zenith's fall rescue, pass the ward too.",
                            "Jedes Teil der Himmelsrüstungen wächst in fünf Stufen mit dir. Jede Stufe bringt mehr Rüstung und Härte, neue Teile erscheinen an der Rüstung (auf Stufe V leuchten manche davon), und die Fähigkeit eines vollen Sets wird stärker. Schon zwei Teile eines Sets bringen einen kleinen Bonus.\n\nStufe IV und V geben zusätzlich einen Stufenschutz: Jedes Teil auf Stufe IV nimmt 2 %% vom erlittenen Schaden, auf Stufe V 4 %% (ein volles Set 8 %% / 16 %%). Er wirkt über die Rüstungsgrenze von 30 hinaus, die jedes volle Set schon auf Stufe III erreicht; die Rüstung, die Stufe IV und V hinzufügen, zählt darum nur in gemischten Sets. Kosten, die jeden Schutz durchdringen, wie Verhungern und die Rettung aus dem Absturz im Zenit, durchdringen auch ihn.")
                    .h("resonance", "Resonance", "Resonanz")
                    .p("resonance.text",
                            "Fight while wearing it. Every monster you defeat adds resonance to each piece (a third of its health); a boss gives half of its health to everyone at the fight. Stage II needs 600 resonance, stage III 1,800, stage IV 4,000 and stage V 8,000.",
                            "Kämpfe, während du sie trägst. Jedes besiegte Monster gibt jedem Teil Resonanz (ein Drittel seiner Lebenspunkte); ein Boss gibt allen, die mitkämpfen, die Hälfte seiner Lebenspunkte. Stufe II braucht 600 Resonanz, Stufe III 1.800, Stufe IV 4.000 und Stufe V 8.000.")
                    .tip("resonance.tip",
                            "The tooltip shows each piece's stage and resonance. When a piece is full, a message tells you.",
                            "Der Tooltip zeigt Stufe und Resonanz jedes Teils. Ist ein Teil voll, bekommst du eine Nachricht.")
                    .anchor("evolution_costs")
                    .h("complete", "Completing the evolution", "Die Entwicklung abschließen")
                    .p("complete.text",
                            "Put the resonating piece into its set's station with the materials below (first for stage II, then for stage III, then for stage IV):",
                            "Leg das resonierende Teil mit den folgenden Materialien in die Station seines Sets (zuerst für Stufe II, dann für Stufe III, dann für Stufe IV):")
                    .p("complete.list",
                            "Titan (%s): a core of the piece's own element and 3 Titan Shards; then 2 cores and 6 shards; then 2 Ascension Splitters of the titan of that element and 2 cores (the multitool: any titan's, any cores).\n\nImperial (%s): 3 Imperial Plating and 2 Ender Gears; then a Colossus Core, 3 Gears and 3 Plating; then 2 splitters of the Sentinel Construct or of the Ender Colossus, a Colossus Core and 3 Plating.\n\nStellar (%s, at night): 12 Stardust; then a Star Core and 16 Stardust; then 2 splitters of one of the three Celestials and a Star Core.\n\nVoid (%s): 8 Void Essence; then a Primordial Core and 12 Void Essence; then 2 splitters of the Void Sovereign and a Primordial Core.\n\nAscendant (%s): a Star Core and 16 Void Essence; then a Primordial Core, a Star Core and a Dragon Heart; then 2 splitters of the First Ascendant, a Primordial Core and a Star Core.",
                            "Titan (%s): ein Kern vom eigenen Element des Teils und 3 Titanensplitter; danach 2 Kerne und 6 Titanensplitter; danach 2 Aufstiegssplitter des Titanen dieses Elements und 2 Kerne (das Multiwerkzeug: die eines beliebigen Titanen, beliebige Kerne).\n\nImperial (%s): 3 Imperiale Panzerplatten und 2 Enderzahnräder; danach ein Kolosskern, 3 Zahnräder und 3 Platten; danach 2 Aufstiegssplitter des Wächterkonstrukts oder des Ender-Kolosses, ein Kolosskern und 3 Platten.\n\nStellar (%s, nachts): 12 Sternenstaub; danach ein Sternkern und 16 Sternenstaub; danach 2 Aufstiegssplitter eines der drei Himmlischen und ein Sternkern.\n\nLeere (%s): 8 Leerenessenz; danach ein Urkern und 12 Leerenessenz; danach 2 Aufstiegssplitter des Leerenherrschers und ein Urkern.\n\nAufgestiegen (%s): ein Sternkern und 16 Leerenessenz; danach ein Urkern, ein Sternkern und ein Drachenherz; danach 2 Aufstiegssplitter des Ersten Aufgestiegenen, ein Urkern und ein Sternkern.",
                            i(Titans.TITAN_FORGE), i(Empire.IMPERIAL_FORGE), i(Stars.SKY_ALTAR), i(Abyss.VOID_INFUSER), i(Abyss.ASCENSION_ALTAR))
                    .p("complete.five",
                            "Stage V is done at the %s for every set: a Spark of the First, a Trial Star, then the set's material: 2 cores of the piece's element (Titan; the multitool any two), a Colossus Core (Imperial), a Star Core (Stellar), a Primordial Core (Void) or a Dragon Heart (Ascendant). The two splitters of stage IV must be of one boss: splitters of different bosses do not stack.",
                            "Stufe V wird für jedes Set am %s abgeschlossen: ein Funke des Ersten, ein Prüfungsstern, dann das Material des Sets: 2 Kerne vom Element des Teils (Titan; das Multiwerkzeug zwei beliebige), ein Kolosskern (Imperial), ein Sternkern (Stellar), ein Urkern (Leere) oder ein Drachenherz (Aufgestiegen). Die zwei Aufstiegssplitter von Stufe IV müssen von einem Boss sein: Splitter verschiedener Bosse lassen sich nicht stapeln.",
                            i(Abyss.ASCENSION_ALTAR))
                    .tip("complete.reset",
                            "Upgrading a piece into the next set starts its evolution over at stage I (the station warns you first), so evolve the set you are going to keep.",
                            "Wertest du ein Teil ins nächste Set auf, beginnt seine Entwicklung wieder auf Stufe I (die Station warnt dich vorher). Entwickle also das Set, das du behalten willst.")
                    .anchor("evolution_pairs")
                    .h("pairs", "Two pieces", "Zwei Teile")
                    .p("pairs.text",
                            "Two or more pieces of a set bring its 2-piece bonus, inside a full set too; two pieces each of two sets bring both:\n\nTitan: each worn element at level I (with all four pieces the full set's element levels take over).\n\nImperial: +0.5 reach.\n\nStellar: slow falling while you sneak in the air (with all four pieces the full set's glide takes over: sneak to drop).\n\nVoid: immune to darkness.\n\nAscendant: +2 hearts.",
                            "Zwei oder mehr Teile eines Sets bringen seinen Zwei-Teile-Bonus, auch in einem vollen Set; je zwei Teile zweier Sets bringen beide:\n\nTitan: jedes getragene Element auf Stufe I (mit allen vier Teilen übernehmen die Elementstufen des vollen Sets).\n\nImperial: +0,5 Reichweite.\n\nStellar: sanft fallen, während du in der Luft schleichst (mit allen vier Teilen übernimmt das Gleiten des vollen Sets: schleichen, um zu fallen).\n\nLeere: immun gegen Dunkelheit.\n\nAufgestiegen: +2 Herzen.")
                    .anchor("evolution_sets")
                    .h("sets", "Set stages", "Set-Stufen")
                    .p("sets.text",
                            "A full set counts as the lowest stage among its four pieces:\n\nTitan: II every element one level higher, III permanent Resistance, IV Titan Stride (a sprinting jump lands with a shockwave of your elements), V Primal Force (%s: all your elements at once).\n\nImperial: II blink 16 blocks every 4 s, III 20 every 3.2 s with a shockwave, IV 24 every 2.55 s, leaving an Afterimage that monsters chase, V 28 every 2.05 s, and %s calls two allied sentinels.\n\nStellar: II Regeneration II at night, III falling stars strike attackers, IV by day too, V the Supernova (%s).\n\nVoid: II dash every 3.2 s, III every 2.55 s, tearing through monsters, IV every 2.05 s, leaving a Void Rift, V every 1.65 s, and the Void Shroud.\n\nAscendant: from II on a farther blink and a faster dash with each stage up to stage V (as the Imperial and Void lines above), III allies near you regenerate, IV the Crown, V the Four Seals.",
                            "Ein volles Set zählt als die niedrigste Stufe seiner vier Teile:\n\nTitan: II jedes Element eine Stufe höher, III dauerhaft Resistenz, IV Titanenschritt (ein Sprintsprung landet mit einer Druckwelle deiner Elemente), V Urgewalt (%s: alle deine Elemente zugleich).\n\nImperial: II Blink 16 Blöcke alle 4 s, III 20 alle 3,2 s mit Druckwelle, IV 24 alle 2,55 s mit einem Nachbild, das Monster jagen, V 28 alle 2,05 s, und %s ruft zwei verbündete Wächter.\n\nStellar: II Regeneration II bei Nacht, III Sternschnuppen treffen Angreifer, IV auch am Tag, V die Supernova (%s).\n\nLeere: II Sprint alle 3,2 s, III alle 2,55 s, reißt Monster mit, IV alle 2,05 s mit einem Leerenriss, V alle 1,65 s, und der Leerenschleier.\n\nAufgestiegen: ab II mit jeder Stufe bis Stufe V ein weiterer Blink und ein schnellerer Sprint (wie in den Zeilen Imperial und Leere oben), III Verbündete in deiner Nähe regenerieren, IV die Krone, V die Vier Siegel.",
                            TOGGLE, TOGGLE, ABILITY)
                    .tip("builds",
                            "From stage II on, every stage also brings a perk, and from stage III on a core socket for a boss's Ascension Splitter. The next chapter, Perks & Sockets, has them all.",
                            "Ab Stufe II bringt jede Stufe auch einen Perk und ab Stufe III einen Kernsockel für den Aufstiegssplitter eines Bosses. Das nächste Kapitel, Perks & Sockel, zeigt sie alle.")
                    .build(),

            // ------------------------------------------------------------------ perks and sockets
            chapter("builds", com.celestialascent.boss.ascension.AscensionItems.SPLITTER, "Perks & Sockets", "Perks & Sockel")
                    .anchor("evolution_perks")
                    .h("perks", "Perks", "Perks")
                    .p("perks.text",
                            "From stage II on, every stage of a piece brings a perk: one of two. The Evolve tab of the station that completes the stage shows both: pick one first (the station waits for it), and change your pick for free until the stage is reached. A perk acts while you wear its piece or, for a weapon or the multitool, while you hold it in your main hand.\n\nIn the Perks tab you choose for free wherever a reached stage has no perk yet (on a piece from before there were perks). Changing a chosen perk costs 1,000 coins at stage II, 5,000 at stage III, 10,000 at stage IV and 50,000 at stage V, paid from the coins you carry or from your bank (one of the two must cover it on its own). Perks and sockets are changed at a station of the piece's own set or at the %s, even while the station's condition is not met.",
                            "Ab Stufe II bringt jede Stufe eines Teils einen Perk: einen von zweien. Der Tab Entwickeln der Station, an der du die Stufe abschließt, zeigt beide: Wähle zuerst einen (die Station wartet darauf) und ändere deine Wahl kostenlos, bis die Stufe erreicht ist. Ein Perk wirkt, solange du sein Teil trägst; bei Waffen und dem Multiwerkzeug, solange du sie in der Haupthand hältst.\n\nIm Tab Perks wählst du kostenlos, wenn eine erreichte Stufe noch keinen Perk hat (bei einem Teil aus der Zeit vor den Perks). Einen gewählten Perk zu ändern kostet 1.000 Münzen auf Stufe II, 5.000 auf Stufe III, 10.000 auf Stufe IV und 50.000 auf Stufe V, bezahlt mit deinen mitgeführten Münzen oder von deinem Bankguthaben (eins von beiden muss es allein decken). Perks und Sockel änderst du an einer Station des Sets, zu dem das Teil gehört, oder am %s, auch wenn die Bedingung der Station gerade nicht erfüllt ist.",
                            i(Abyss.ASCENSION_ALTAR))
                    .h("perks.helmet", "Helmet", "Helm")
                    .p("perks.helmet.list",
                            "II Hunter's Sight: Monsters under your crosshair within 32 blocks glow for you for 5 s\nII Clear Head: Blindness and Nausea last half as long\nIII Headhunter: Critical hits deal 10%% more damage\nIII Vigilance: Projectiles from behind deal 25%% less damage\nIV Weak Spot: +10%% damage against targets under 30%% health\nIV Iron Will: Under 30%% health you take 4%% less damage\nV Focus: Every 5th hit on the same target deals 50%% more damage\nV Presence of Mind: A hit that takes over 20%% of your max health gives you Resistance II for 2 s (at most every 30 s)",
                            "II Jägerblick: Monster unter deinem Fadenkreuz im Umkreis von 32 Blöcken leuchten 5 s lang für dich auf\nII Klarer Kopf: Blindheit und Übelkeit halten nur halb so lange an\nIII Kopfjäger: Kritische Treffer verursachen 10 %% mehr Schaden\nIII Wachsamkeit: Geschosse von hinten verursachen 25 %% weniger Schaden\nIV Schwachstelle: +10 %% Schaden gegen Ziele unter 30 %% Leben\nIV Eiserner Wille: Unter 30 %% Leben nimmst du 4 %% weniger Schaden\nV Fokus: Jeder 5. Treffer auf dasselbe Ziel verursacht 50 %% mehr Schaden\nV Geistesgegenwart: Ein Treffer, der dir über 20 %% deines maximalen Lebens nimmt, gibt dir 2 s lang Resistenz II (höchstens alle 30 s)")
                    .h("perks.chestplate", "Chestplate", "Harnisch")
                    .p("perks.chestplate.list",
                            "II Battle Lust: A kill gives you 15%% more damage for 5 s\nII Padding: +2 max health\nIII Lifesteal: 3%% of your melee damage heals you\nIII Bulwark: Bosses knock you back 25%% less\nIV Bloodrush: +5%% damage for each kill in the last 10 s (at most 3)\nIV Second Skin: Every 20 s a barrier absorbs up to 4 damage\nV Titan Heart: +10%% damage while you are above 80%% health\nV Unbending: +4 max health; a hit that takes over 30%% of your max health deals 15%% less",
                            "II Kampfeslust: Ein besiegter Gegner gibt dir 15 %% mehr Schaden für 5 s\nII Polsterung: +2 maximale Lebenspunkte\nIII Lebensraub: 3 %% deines Nahkampfschadens heilen dich\nIII Bollwerk: Bosse stoßen dich 25 %% weniger zurück\nIV Blutrausch: +5 %% Schaden für jeden besiegten Gegner der letzten 10 s (höchstens 3)\nIV Zweite Haut: Alle 20 s fängt eine Barriere bis zu 4 Schaden ab\nV Titanenherz: +10 %% Schaden, solange du über 80 %% Leben hast\nV Unbeugsam: +4 maximale Lebenspunkte; ein Treffer, der dir über 30 %% deines maximalen Lebens nimmt, verursacht 15 %% weniger")
                    .h("perks.leggings", "Leggings", "Beinschutz")
                    .p("perks.leggings.list",
                            "II Charge: +10%% speed while sprinting\nII Firm Stance: You are knocked back 10%% less, by bosses' pushes too\nIII Breakthrough: Sprinting pushes small monsters aside\nIII Endurance: Your hunger drains 25%% slower\nIV Nimble: +10%% speed for 3 s after you take a hit\nIV Rock: You take 15%% less damage while sneaking\nV Hunting Fever: +15%% speed while a boss fights near you\nV Roots: While sneaking: no knockback, bosses' pushes halved and 2%% less damage taken",
                            "II Ansturm: +10 %% Tempo beim Sprinten\nII Standfest: Du wirst 10 %% weniger zurückgestoßen, auch von den Stößen der Bosse\nIII Durchbruch: Beim Sprinten schiebst du kleine Monster beiseite\nIII Ausdauer: Dein Hunger nimmt 25 %% langsamer zu\nIV Flink: +10 %% Tempo für 3 s, nachdem du getroffen wurdest\nIV Fels: Beim Schleichen nimmst du 15 %% weniger Schaden\nV Jagdfieber: +15 %% Tempo, solange ein Boss in deiner Nähe kämpft\nV Wurzeln: Beim Schleichen: kein Rückstoß, Stöße von Bossen halbiert und 2 %% weniger Schaden")
                    .h("perks.boots", "Boots", "Stiefel")
                    .p("perks.boots.list",
                            "II Light Foot: +0.5 step height: you walk up full blocks\nII Soft Landing: You take 50%% less fall damage\nIII Spring: You jump 1 block higher\nIII Sure Footing: No sliding on ice, no slowing in soul sand, honey or cobwebs\nIV Stomper: Landing from 4 or more blocks deals monsters within 3 blocks 1 damage per block beyond 3 (at most 8)\nIV Featherfall: No fall damage from falls of up to 8 blocks\nV Double Jump: Jump once more in the air (every 3 s)\nV Air Step: Hover for 0.5 s when you step off an edge",
                            "II Leichtfuß: +0,5 Schritthöhe: du gehst ganze Blöcke hinauf\nII Sanfte Landung: Du nimmst 50 %% weniger Fallschaden\nIII Sprungkraft: Du springst 1 Block höher\nIII Trittsicher: Kein Rutschen auf Eis, kein Abbremsen in Seelensand, Honig oder Spinnweben\nIV Stampfer: Landest du aus 4 oder mehr Blöcken, erleiden Monster im Umkreis von 3 Blöcken 1 Schaden je Block über 3 (höchstens 8)\nIV Federfall: Kein Fallschaden bei Stürzen bis 8 Blöcke\nV Doppelsprung: Spring in der Luft ein zweites Mal (alle 3 s)\nV Luftschritt: Schwebe 0,5 s lang, wenn du über eine Kante trittst")
                    .h("perks.sword", "Sword", "Schwert")
                    .p("perks.sword.list",
                            "II Edge: +5%% damage\nII Flow: +5%% attack speed\nIII Keen Edge: Critical hits deal 15%% more damage\nIII Bleed: Hits make the target bleed: 1 damage a second for 3 s\nIV Execution: +20%% damage against targets under 25%% health (bosses: +10%%)\nIV Scythe: Your sweep attack covers 50%% more ground\nV Star Blade: Every 4th hit sends a blade wave 6 blocks ahead (50%% of the sword's damage)\nV Soul Harvest: Each kill heals 2 hearts",
                            "II Schneide: +5 %% Schaden\nII Schwung: +5 %% Angriffstempo\nIII Scharfe Klinge: Kritische Treffer verursachen 15 %% mehr Schaden\nIII Blutung: Treffer lassen das Ziel bluten: 1 Schaden pro Sekunde für 3 s\nIV Hinrichtung: +20 %% Schaden gegen Ziele unter 25 %% Leben (Bosse: +10 %%)\nIV Sense: Dein Schwungangriff deckt 50 %% mehr Fläche ab\nV Sternenklinge: Jeder 4. Treffer schickt eine Klingenwelle 6 Blöcke nach vorn (50 %% des Schwertschadens)\nV Seelenernte: Jeder besiegte Gegner heilt 2 Herzen")
                    .h("perks.battleaxe", "Battleaxe", "Kampfaxt")
                    .p("perks.battleaxe.list",
                            "II Heft: +5%% damage\nII Woodcutter: +50%% mining speed on logs and wood\nIII Cleaver: Hits ignore 10%% of the target's armor\nIII Concussion: Hits slow the target for 1 s (not bosses)\nIV Quake: Critical hits send out a shockwave: 30%% of the axe's damage to monsters within 3 blocks\nIV Armorbreaker: Hits take 2 armor off the target for 5 s (up to 3 times)\nV Executioner's Axe: Fully charged blows deal 25%% more damage\nV Whirlwind: Hit while sneaking to spin: 60%% of the axe's damage to monsters within 3 blocks (every 6 s)",
                            "II Wucht: +5 %% Schaden\nII Holzfäller: +50 %% Abbautempo bei Stämmen und Holz\nIII Spalter: Treffer ignorieren 10 %% der Rüstung des Ziels\nIII Erschütterung: Treffer verlangsamen das Ziel 1 s lang (keine Bosse)\nIV Beben: Kritische Treffer lösen eine Schockwelle aus: 30 %% des Axtschadens an Monster im Umkreis von 3 Blöcken\nIV Panzerbrecher: Treffer nehmen dem Ziel 2 Rüstungspunkte für 5 s (bis zu 3-mal)\nV Henkersbeil: Voll aufgeladene Schläge verursachen 25 %% mehr Schaden\nV Wirbelwind: Schlag beim Schleichen zu und dreh dich: 60 %% des Axtschadens an Monster im Umkreis von 3 Blöcken (alle 6 s)")
                    .h("perks.multitool", "Multitool", "Multiwerkzeug")
                    .p("perks.multitool.list",
                            "II Quick Hands: +15%% mining speed\nII Fortune's Favor: +1 Fortune level on the blocks you mine (not with Silk Touch)\nIII Long Reach: +1 block of mining reach\nIII Smelting: Ores and raw ores drop smelted (not with Silk Touch)\nIV Tunneler: Sneak to mine one ring wider: 3×3, or 5×5 where the 3×3 is on\nIV Lumberjack: Breaking a log of a grown tree fells the tree from there up and out, never down (up to 128 logs; sneak to break one)\nV Vein Finder: Breaking an ore mines its whole vein (up to 16 blocks)\nV Magnet: Drops and experience come straight to you; loose items and experience within 6 blocks fly to you",
                            "II Flinke Hände: +15 %% Abbautempo\nII Glücksgunst: +1 Stufe Glück auf die Blöcke, die du abbaust (nicht mit Behutsamkeit)\nIII Weiter Griff: +1 Block Abbaureichweite\nIII Schmelze: Erze und Roherze fallen geschmolzen ab (nicht mit Behutsamkeit)\nIV Tunnelgräber: Beim Schleichen baust du einen Ring breiter ab: 3×3, oder 5×5, wo das 3×3 an ist\nIV Baumfäller: Ein abgebauter Stamm eines gewachsenen Baums bringt den Baum von dort aufwärts und seitwärts zu Fall, nie abwärts (bis zu 128 Stämme; schleichend nur einen)\nV Adernfinder: Ein abgebautes Erz baut die ganze Ader ab (bis zu 16 Blöcke)\nV Magnet: Beute und Erfahrung kommen direkt zu dir; lose Gegenstände und Erfahrung im Umkreis von 6 Blöcken fliegen zu dir")
                    .tip("perks.lumberjack",
                            "Lumberjack fells only what grew: with planks, doors, fences, glass, wall torches, lanterns or the like right beside its logs, a trunk counts as built, and Lumberjack leaves it alone. Torches standing on the ground don't matter.",
                            "Der Perk Baumfäller fällt nur, was gewachsen ist: Stehen Bretter, Türen, Zäune, Glas, Wandfackeln, Laternen oder Ähnliches direkt neben seinen Stämmen, gilt ein Baum als gebaut, und der Perk lässt ihn stehen. Fackeln, die auf dem Boden stehen, stören nicht.")
                    .anchor("evolution_sockets")
                    .h("sockets", "Sockets", "Sockel")
                    .p("sockets.text",
                            "Stage III opens a core socket, stage IV a second and stage V a third. In the station's Sockets tab, click the empty socket with an %s on the cursor to set it in. Taking it out again costs 10,000 coins (an Ender Aster); you get it back intact.\n\nA boss's splitter gives one power in armor and another in a weapon or the multitool. Armor powers act from every piece you wear, weapon powers only from what you hold in your main hand. Copies add up (three Frost Titan splitters in your armor slow an attacker for 3 s), but the same power counts at most 3 times across all your gear; the tooltip strikes through the copies beyond that, which do nothing. A boss's armor power and its weapon power are two different powers.\n\nUpgrading a piece with perks or splitters into the next set waits for your confirmation at the station: its perks are cleared, and you get its splitters back.",
                            "Stufe III öffnet einen Kernsockel, Stufe IV einen zweiten und Stufe V einen dritten. Klicke im Tab Sockel der Station mit einem %s am Mauszeiger auf den leeren Sockel, um den Splitter einzusetzen. Ihn wieder herauszunehmen kostet 10.000 Münzen (einen Enderaster); du bekommst ihn unversehrt zurück.\n\nDer Aufstiegssplitter eines Bosses gibt in der Rüstung eine Kraft und in einer Waffe oder dem Multiwerkzeug eine andere. Rüstungskräfte wirken aus jedem Teil, das du trägst, Waffenkräfte nur aus dem, was du in der Haupthand hältst. Gleiche Kräfte addieren sich (drei Aufstiegssplitter des Frosttitanen in deiner Rüstung verlangsamen einen Angreifer 3 s lang), aber dieselbe Kraft zählt in deiner ganzen Ausrüstung höchstens 3-mal; was darüber hinausgeht, bewirkt nichts, und der Tooltip streicht es durch. Die Rüstungskraft und die Waffenkraft eines Bosses sind zwei verschiedene Kräfte.\n\nWertest du ein Teil mit Perks oder Aufstiegssplittern ins nächste Set auf, wartet die Station auf deine Bestätigung: Seine Perks werden gelöscht, seine Aufstiegssplitter bekommst du zurück.",
                            i(com.celestialascent.boss.ascension.AscensionItems.SPLITTER))
                    .h("sockets.armor", "On armor", "Auf Rüstung")
                    .p("sockets.armor.list",
                            "%s: Attackers are slowed for 1 s (not bosses)\n%s: In water or rain, half a heart of healing every 10 s\n%s: +5%% speed\n%s: Attackers burn for 2 s\n%s: You take 1.25%% less damage\n%s: 10%% chance to dodge a projectile with a short teleport\n%s: You take 15%% less fall damage\n%s: 5%% chance to dodge a melee hit in a burst of mist\n%s: In daylight under the open sky, half a heart of healing every 8 s\n%s: +2 max health\n%s: You take 1%% less damage, +1 max health, +3%% speed",
                            "%s: Angreifer werden 1 s lang verlangsamt (keine Bosse)\n%s: In Wasser oder Regen ein halbes Herz Heilung alle 10 s\n%s: +5 %% Tempo\n%s: Angreifer brennen 2 s lang\n%s: Du nimmst 1,25 %% weniger Schaden\n%s: 10 %% Chance, einem Geschoss mit einem kurzen Teleport auszuweichen\n%s: Du nimmst 15 %% weniger Fallschaden\n%s: 5 %% Chance, einem Nahkampftreffer in einer Nebelwolke auszuweichen\n%s: Bei Tageslicht unter freiem Himmel ein halbes Herz Heilung alle 8 s\n%s: +2 maximale Lebenspunkte\n%s: Du nimmst 1 %% weniger Schaden, +1 maximaler Lebenspunkt, +3 %% Tempo",
                            ladder())
                    .h("sockets.weapon", "On a weapon", "Auf einer Waffe")
                    .p("sockets.weapon.list",
                            "%s: Hits slow the target for 2 s (not bosses)\n%s: Hits push the target back with a small wave (not bosses)\n%s: 10%% chance of a lightning strike (2 damage)\n%s: Hits set the target on fire for 3 s\n%s: Hits ignore 5%% of the target's armor\n%s: +0.5 attack reach\n%s: +10%% damage against flying monsters\n%s: Hits blind the target for 1 s, at most every 5 s (not bosses)\n%s: +10%% damage against undead\n%s: 2%% of your melee damage heals you\n%s: +5%% damage",
                            "%s: Treffer verlangsamen das Ziel 2 s lang (keine Bosse)\n%s: Treffer stoßen das Ziel mit einer kleinen Welle zurück (keine Bosse)\n%s: 10 %% Chance auf einen Blitzschlag (2 Schaden)\n%s: Treffer setzen das Ziel 3 s lang in Brand\n%s: Treffer ignorieren 5 %% der Rüstung des Ziels\n%s: +0,5 Angriffsreichweite\n%s: +10 %% Schaden gegen fliegende Monster\n%s: Treffer blenden das Ziel 1 s lang, höchstens alle 5 s (keine Bosse)\n%s: +10 %% Schaden gegen Untote\n%s: 2 %% deines Nahkampfschadens heilen dich\n%s: +5 %% Schaden",
                            ladder())
                    .tip("sockets.limits",
                            "Against a boss, the percentage damage bonuses of all your perks and sockets together add at most +30%%, and their lifesteal heals at most 5%% of the damage you deal it. Socket powers never slow, blind or push a boss, though their fire and lightning do reach it. And no power dodges what a warning zone has announced: step out of it.",
                            "Gegen einen Boss bringen die prozentualen Schadensboni all deiner Perks und Sockel zusammen höchstens +30 %%, und ihr Lebensraub heilt höchstens 5 %% des Schadens, den du ihm zufügst. Sockelkräfte verlangsamen, blenden oder stoßen einen Boss nie, ihr Feuer und ihre Blitze treffen ihn aber. Und keine Kraft weicht dem aus, was eine Warnzone angekündigt hat: Raus aus der Zone!")
                    .build(),

            // ------------------------------------------------------------------ weapons and tools
            chapter("weapons", com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.STELLAR, com.celestialascent.weapons.WeaponKind.SWORD), "Weapons & Tools", "Waffen & Werkzeuge")
                    .anchor("weapons")
                    .p("intro",
                            "Every armor tier has three weapons of its own: a sword, a battleaxe and a multitool. They are forged at the same stations as the armor, keep their enchantments and names, and evolve like it.",
                            "Jede Rüstungsstufe hat drei eigene Waffen: ein Schwert, eine Kampfaxt und ein Multiwerkzeug. Sie werden an denselben Stationen wie die Rüstung geschmiedet, behalten Verzauberungen und Namen und entwickeln sich wie sie.")
                    .items(st(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.SWORD), 1), st(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, com.celestialascent.weapons.WeaponKind.BATTLEAXE), 1), st(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.STELLAR, com.celestialascent.weapons.WeaponKind.MULTITOOL), 1),
                            st(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.VOID, com.celestialascent.weapons.WeaponKind.SWORD), 1), st(com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.ASCENDANT, com.celestialascent.weapons.WeaponKind.BATTLEAXE), 1))
                    .p("stats",
                            "Damage (sword / battleaxe / multitool):\nTitan 9 / 11 / 7\nImperial 10 / 12 / 8\nStellar 11 / 13 / 9\nVoid 12 / 14 / 10\nAscendant 14 / 16 / 12 (unbreakable)\n\nThe battleaxe is a real axe (it disables shields and strips logs). The multitool is a pickaxe, an axe and a shovel in one.",
                            "Schaden (Schwert / Kampfaxt / Multiwerkzeug):\nTitan 9 / 11 / 7\nImperial 10 / 12 / 8\nStellar 11 / 13 / 9\nLeere 12 / 14 / 10\nAufstieg 14 / 16 / 12 (unzerstörbar)\n\nDie Kampfaxt ist eine echte Axt (sie schaltet Schilde aus und entrindet Stämme). Das Multiwerkzeug ist Spitzhacke, Axt und Schaufel in einem.")
                    .anchor("forge")
                    .h("forge", "Forging", "Schmieden")
                    .p("forge.text",
                            "Start from a netherite sword, axe or pickaxe (for the multitool) and upgrade it tier by tier. Each step costs what that tier's helmet costs.",
                            "Fang mit einem Netheritschwert, einer Netheritaxt oder einer Netheritspitzhacke (für das Multiwerkzeug) an und werte sie Stufe für Stufe auf. Jeder Schritt kostet so viel wie der Helm dieser Stufe.")
                    .station(Titans.TITAN_FORGE, () -> Titans.FORGE, () -> Items.NETHERITE_SWORD,
                            List.of(st(Titans.CORES.get(Element.FROST), 1), st(Titans.TITAN_SHARD, 4)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.SWORD).get())
                    .station(Titans.TITAN_FORGE, () -> Titans.FORGE, () -> Items.NETHERITE_PICKAXE,
                            List.of(st(Titans.CORES.get(Element.STORM), 1), st(Titans.TITAN_SHARD, 4)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.MULTITOOL).get())
                    .station(Empire.IMPERIAL_FORGE, () -> Empire.FORGE, () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.TITAN, com.celestialascent.weapons.WeaponKind.BATTLEAXE).get(),
                            List.of(st(Empire.IMPERIAL_PLATING, 4), st(Empire.ENDER_GEAR, 2)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, com.celestialascent.weapons.WeaponKind.BATTLEAXE).get())
                    .station(Stars.SKY_ALTAR, () -> Stars.SKY_ALTAR_TYPE, () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.IMPERIAL, com.celestialascent.weapons.WeaponKind.SWORD).get(),
                            List.of(st(Stars.STAR_CORE, 1), st(Stars.STARDUST, 16)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.STELLAR, com.celestialascent.weapons.WeaponKind.SWORD).get())
                    .station(Abyss.VOID_INFUSER, () -> Abyss.INFUSER, () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.STELLAR, com.celestialascent.weapons.WeaponKind.MULTITOOL).get(),
                            List.of(st(Abyss.VOID_ESSENCE, 8), st(Stars.STARDUST, 8)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.VOID, com.celestialascent.weapons.WeaponKind.MULTITOOL).get())
                    .station(Abyss.ASCENSION_ALTAR, () -> Abyss.ASCENSION, () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.VOID, com.celestialascent.weapons.WeaponKind.SWORD).get(),
                            List.of(st(Abyss.PRIMORDIAL_CORE, 1), st(Stars.STAR_CORE, 1), st(Abyss.VOID_ESSENCE, 16)), () -> com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.ASCENDANT, com.celestialascent.weapons.WeaponKind.SWORD).get())
                    .tip("forge.element",
                            "Titan swords and battleaxes take on the element of the core, like titan armor. Re-infuse them with another core and 2 shards. The titan multitool takes any core and has no element.",
                            "Titanenschwerter und -kampfäxte nehmen wie die Titanenrüstung das Element des Kerns an. Mit einem anderen Kern und 2 Splittern lassen sie sich neu durchdringen. Das Titanen-Multiwerkzeug nimmt jeden Kern und hat kein Element.")
                    .h("abilities", "Abilities", "Fähigkeiten")
                    .p("abilities.list",
                            "Swords and battleaxes (values for stage I / II / III / IV / V):\n\nTitan, by element: Frost slows (Slowness II, 3 / 4 / 5 / 6 / 7 s). Tide knocks back further (+1 / 1.5 / 2 / 2.5 / 3) and does +2 damage in water or rain. Storm: 20%% chance that lightning arcs to 2 / 3 / 4 / 5 / 6 enemies for 30 / 40 / 50 / 60 / 70%% of the damage. Magma burns (4 / 6 / 8 / 10 / 12 s).\n\nImperial: Ender Strike. Right-click to dash up to 6 / 8 / 10 / 12 / 14 blocks to the enemy you look at and strike it (cooldown 8 / 7 / 6 / 5 / 4.25 s).\n\nStellar: a critical hit at night, or anywhere in the Fallen Stars, calls a falling star onto the target: 4 / 6 / 8 / 10 / 12 damage around it (every 3 s at most).\n\nVoid: 20 / 30 / 40 / 45 / 50%% of each hit ignores armor, and you heal 5 / 8 / 12 / 14 / 16%% of the damage you deal.\n\nAscendant: Frost's slow, Magma's fire, Ender Strike, falling stars by day too, and the Void's pierce and healing.",
                            "Schwerter und Kampfäxte (Werte für Stufe I / II / III / IV / V):\n\nTitan, je nach Element: Frost verlangsamt (Langsamkeit II, 3 / 4 / 5 / 6 / 7 s). Gezeiten stößt weiter zurück (+1 / 1,5 / 2 / 2,5 / 3) und macht in Wasser oder Regen +2 Schaden. Sturm: Mit 20 %% Chance springt ein Blitz auf 2 / 3 / 4 / 5 / 6 Gegner über (30 / 40 / 50 / 60 / 70 %% des Schadens). Magma setzt in Brand (4 / 6 / 8 / 10 / 12 s).\n\nImperial: Enderstoß. Rechtsklick, um bis zu 6 / 8 / 10 / 12 / 14 Blöcke zum anvisierten Gegner zu sprinten und zuzuschlagen (Abklingzeit 8 / 7 / 6 / 5 / 4,25 s).\n\nStellar: Ein kritischer Treffer bei Nacht, oder überall in den Gefallenen Sternen, ruft eine Sternschnuppe auf das Ziel: 4 / 6 / 8 / 10 / 12 Schaden um es herum (höchstens alle 3 s).\n\nLeere: 20 / 30 / 40 / 45 / 50 %% jedes Treffers ignorieren Rüstung, und du heilst 5 / 8 / 12 / 14 / 16 %% des verursachten Schadens.\n\nAufstieg: die Verlangsamung von Frost, das Feuer von Magma, Enderstoß, Sternschnuppen auch am Tag und Durchschlag und Heilung der Leere.")
                    .p("abilities.multitool",
                            "Multitools: from Imperial on, sneak and right-click in the air to switch 3x3 mining on or off. From Stellar on, mining an ore makes every ore within 5 / 7 / 9 / 10 / 11 blocks glow through the rock for 5 seconds. From Void on, what you mine goes straight into your inventory.",
                            "Multiwerkzeuge: Ab Imperial schaltest du mit Schleichen und Rechtsklick in die Luft den 3×3-Abbau ein oder aus. Ab Stellar leuchten beim Abbau eines Erzes alle Erze im Umkreis von 5 / 7 / 9 / 10 / 11 Blöcken 5 Sekunden lang durch den Stein. Ab Leere landet Abgebautes direkt in deinem Inventar.")
                    .anchor("weapon_evolution")
                    .h("evolution", "Evolution", "Entwicklung")
                    .p("evolution.text",
                            "Weapons evolve through five stages like armor. Defeat monsters with the weapon in your main hand to fill its resonance (a boss counts for everyone at the fight; a multitool also gains 2 per ore). Stage II needs 600, stage III 1,800, stage IV 4,000, stage V 8,000. Then complete the evolution where the tier's armor does, with the same materials (titan swords and battleaxes: cores of their own element and splitters of its titan; the titan multitool: any cores and any one titan's splitters; stage V at the Ascension Altar).",
                            "Waffen entwickeln sich wie Rüstung in fünf Stufen. Besiege Monster mit der Waffe in deiner Haupthand, um ihre Resonanz zu füllen (ein Boss zählt für alle, die mitkämpfen; ein Multiwerkzeug bekommt außerdem 2 pro Erz). Stufe II braucht 600, Stufe III 1.800, Stufe IV 4.000, Stufe V 8.000. Schließ die Entwicklung dann dort ab, wo es die Rüstung ihrer Stufe tut, mit denselben Materialien (Titanenschwerter und -kampfäxte: Kerne ihres eigenen Elements und Aufstiegssplitter seines Titanen; das Titanen-Multiwerkzeug: beliebige Kerne und die Aufstiegssplitter eines beliebigen Titanen; Stufe V am Aufstiegsaltar).")
                    .p("evolution.gains",
                            "Swords and battleaxes gain, at stages II / III / IV / V: Titan +1 / +2 / +3 / +4, Imperial +1 / +2 / +4 / +6, Stellar +1 / +2 / +4 / +5, Void +1 / +2 / +4 / +5, Ascendant +1 / +2 / +3 / +4 damage (the multitool: +1 mining speed a stage); each stage strengthens the ability and changes the weapon's look; at stage V it glows.",
                            "Schwerter und Kampfäxte bekommen auf Stufe II / III / IV / V: Titan +1 / +2 / +3 / +4, Imperial +1 / +2 / +4 / +6, Stellar +1 / +2 / +4 / +5, Leere +1 / +2 / +4 / +5, Aufstieg +1 / +2 / +3 / +4 Schaden (das Multiwerkzeug: +1 Abbautempo je Stufe); jede Stufe stärkt die Fähigkeit und verändert das Aussehen der Waffe; auf Stufe V leuchtet sie.")
                    .p("evolution.builds",
                            "Weapons and multitools take perks and core sockets as armor does (see the chapter Perks & Sockets). Their perks and socket powers act while you hold them in your main hand; a splitter gives its weapon power here, not the armor one.",
                            "Waffen und Multiwerkzeuge haben Perks und Kernsockel wie die Rüstung (siehe das Kapitel Perks & Sockel). Ihre Perks und Sockelkräfte wirken, solange du sie in der Haupthand hältst; ein Aufstiegssplitter gibt hier seine Waffenkraft, nicht die für Rüstung.")
                    .anchor("counters")
                    .h("counters", "Boss weaknesses", "Schwächen der Bosse")
                    .p("counters.text",
                            "A boss takes 1.5x damage from what it is weak to and half from what it resists:\n\nFrost Titan: Magma; resists Frost\nMagma Titan: Frost; resists Magma\nTide Titan: Storm; resists Tide\nStorm Titan: Tide; resists Storm\nSentinel, Ender Colossus: Storm\nThe three Celestials: Imperial weapons\nVoid Sovereign: Stellar weapons\n\nAscendant weapons do 1.25x against every boss. Only the weapon in your main hand counts, not projectiles, and one hit still takes at most 8%% of a boss's health.",
                            "Ein Boss nimmt 1,5-fachen Schaden von dem, wogegen er schwach ist, und halben von dem, dem er widersteht:\n\nFrosttitan: Magma; widersteht Frost\nMagmatitan: Frost; widersteht Magma\nGezeitentitan: Sturm; widersteht Gezeiten\nSturmtitan: Gezeiten; widersteht Sturm\nWächter, Ender-Koloss: Sturm\nDie drei Himmlischen: Imperiale Waffen\nLeerenherrscher: Stellare Waffen\n\nAufstiegswaffen verursachen gegen jeden Boss 1,25-fachen Schaden. Es zählt nur die Waffe in deiner Haupthand, keine Geschosse, und ein Treffer nimmt weiterhin höchstens 8 %% der Lebenspunkte eines Bosses.")
                    .h("enchantments", "Celestial enchantments", "Himmlische Verzauberungen")
                    .p("enchantments.list",
                            "Celestial Bane (I-V): +2.5 damage per level against bosses, the Ender Dragon and the Wither.\n\nStage Breaker (I-III): for 6 / 8 / 10 s after a boss reaches a new stage, your hits on it do 20 / 35 / 50%% more.\n\nStarward (I-IV, armor): 6%% less damage per level from the attacks of this mod's bosses, at most 40%% for all pieces together.\n\nResonance (I-III, armor and these weapons): 25%% more resonance per level.",
                            "Himmelsbann (I-V): +2,5 Schaden pro Stufe gegen Bosse, den Enderdrachen und den Wither.\n\nStufenbrecher (I-III): 6 / 8 / 10 s, nachdem ein Boss eine neue Stufe erreicht, verursachen deine Treffer an ihm 20 / 35 / 50 %% mehr.\n\nSternenwehr (I-IV, Rüstung): 6 %% weniger Schaden pro Stufe durch die Angriffe der Bosse dieser Mod, höchstens 40 %% für alle Teile zusammen.\n\nResonanz (I-III, Rüstung und diese Waffen): 25 %% mehr Resonanz pro Stufe.")
                    .tip("enchantments.where",
                            "You won't find them at an enchanting table or a librarian. Every boss has a 35%% chance to drop one as a book (titans the lower levels), and a Relic Dealer sells them at level I (Journeyman) and II (Master).",
                            "Am Zaubertisch oder beim Bibliothekar findest du sie nicht. Jeder Boss lässt mit 35 %% Chance eines als Buch fallen (Titanen die niedrigeren Stufen), und ein Reliquienhändler verkauft sie auf Stufe I (Geselle) und II (Meister).")
                    .h("oil", "Celestial Oil", "Himmelsöl")
                    .p("oil.text",
                            "Right-click with %s while your other hand holds a weapon or tool. For 5 minutes it does 25%% more damage against bosses; it glints while the oil lasts and its tooltip shows the time left.",
                            "Rechtsklicke mit %s, während die andere Hand eine Waffe oder ein Werkzeug hält. 5 Minuten lang verursacht sie 25 %% mehr Schaden gegen Bosse; solange das Öl hält, glänzt sie, und ihr Tooltip zeigt die Restzeit.",
                            i(com.celestialascent.weapons.Consumables.CELESTIAL_OIL))
                    .craft("celestial_oil")
                    .h("steadfast", "Potion of Steadfastness", "Trank der Standhaftigkeit")
                    .p("steadfast.text",
                            "Takes 40%% off the damage of boss ultimates, the big stage-3 attacks your action bar warns you about (other attacks are not affected). Brew a %s into an Awkward Potion for 3:00, then add redstone for 8:00.",
                            "Nimmt 40 %% des Schadens von Ultimate-Angriffen der Bosse weg, den großen Angriffen der dritten Stufe, vor denen dich die Aktionsleiste warnt (andere Angriffe sind nicht betroffen). Braue einen %s in einen Seltsamen Trank für 3:00, dann mit Redstone für 8:00.",
                            i(Titans.TITAN_SHARD))
                    .build(),

            // ------------------------------------------------------------------ lore (the ruins' inscriptions)
            chapter(LORE, com.celestialascent.ruins.Ruins.LORE_TABLET, "Inscriptions", "Inschriften")
                    .p("intro",
                            "Ancient tablets stand in the ruins around the bosses' arenas. Use one to read it, and its inscription is copied into this chapter. One tablet in every ruin tells how to wake its boss.",
                            "In den Ruinen rund um die Arenen der Bosse stehen uralte Tafeln. Benutze eine, um sie zu lesen, dann wird ihre Inschrift in dieses Kapitel übertragen. Eine Tafel in jeder Ruine verrät, wie man ihren Boss weckt.")
                    .tip("vaults",
                            "Every ruin hides a vault beneath one of its outlying buildings: chambers with chests, guardians and most of the tablets. Its loot helps on the way, but it is never as good as the boss's own.",
                            "Jede Ruine verbirgt unter einem ihrer Außengebäude ein Gewölbe: Kammern mit Truhen, Wächtern und den meisten Tafeln. Seine Beute hilft auf dem Weg, ist aber nie so gut wie die des Bosses selbst.")
                    .build(),

            // ------------------------------------------------------------------ constellations
            chapter("constellations", Stars.STARDUST, "Constellations", "Sternbilder")
                    .p("intro",
                            "The first time you defeat a boss, its constellation appears in your night sky (only you see your own) and you keep a bonus forever:",
                            "Wenn du einen Boss zum ersten Mal besiegst, erscheint sein Sternbild an deinem Nachthimmel (nur du siehst deine eigenen) und du behältst für immer einen Bonus:")
                    .p("list",
                            "%s: +1 armor\n%s: breath lasts longer\n%s: +3%% speed\n%s: burning ends sooner\n%s: +1 heart\n%s: +1 armor toughness\n%s: +0.5 reach\n%s: +10%% swim speed\n%s: +1 heart\n%s: +5%% attack damage\n%s: +2 hearts",
                            "%s: +1 Rüstung\n%s: Atem hält länger\n%s: +3 %% Tempo\n%s: Brennen endet früher\n%s: +1 Herz\n%s: +1 Rüstungshärte\n%s: +0,5 Reichweite\n%s: +10 %% Schwimmtempo\n%s: +1 Herz\n%s: +5 %% Angriffsschaden\n%s: +2 Herzen",
                            e(Titans.FROST_TITAN), e(Titans.TIDE_TITAN), e(Titans.STORM_TITAN), e(Titans.MAGMA_TITAN), e(() -> EntityType.ENDER_DRAGON),
                            e(Empire.COLOSSUS), e(Stars.SERAPH), e(Stars.LEVIATHAN), e(Stars.HERALD), e(Abyss.VOID_SOVEREIGN),
                            e(com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT))
                    .tip("look",
                            "Look up on a clear night to see them.",
                            "Schau in einer klaren Nacht nach oben, um sie zu sehen.")
                    .build(),

            // ------------------------------------------------------------------ projecte
            chapter("projecte", () -> Items.NETHER_STAR, "ProjectE", "ProjectE")
                    .p("intro",
                            "ProjectE is optional. If it is installed:",
                            "ProjectE ist optional. Wenn es installiert ist:")
                    .p("emc",
                            "Every Celestial Ascent item has an EMC value, so you can learn it in a Transmutation Table. Boss drops are worth a lot (a Titan Shard 250,000 EMC), crafted items what goes into them.",
                            "Jedes Item aus Celestial Ascent hat einen EMC-Wert und lässt sich im Transmutationstisch lernen. Bossbeute ist viel wert (ein Titanensplitter 250.000 EMC), Hergestelltes so viel wie seine Zutaten.")
                    .p("repair",
                            "Damaged Celestial armor repairs itself once a second using EMC from your transmutation knowledge. Server owners can turn this off in the config (emcRepair).",
                            "Beschädigte Rüstung aus dieser Mod repariert sich einmal pro Sekunde mit EMC aus deinem Transmutationswissen. Serverbetreiber können das in der Konfiguration abschalten (emcRepair).")
                    .tip("without",
                            "Without ProjectE none of this applies. Everything else works the same.",
                            "Ohne ProjectE gilt nichts davon. Alles andere funktioniert genauso.")
                    .build()
    );

    /** Chapter by id, or null. */
    public static Chapter byId(String id) {
        for (Chapter c : ALL) if (c.id().equals(id)) return c;
        return null;
    }
}

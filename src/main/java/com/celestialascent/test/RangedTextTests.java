package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.Units;
import com.celestialascent.core.station.StationRecipe;
import com.celestialascent.core.station.StationType;
import com.celestialascent.datagen.LangGenDe;
import com.celestialascent.evolution.Stages;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkKind;
import com.celestialascent.evolution.perk.PerkOption;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponAbilities;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import com.celestialascent.weapons.Weapons;
import com.celestialascent.weapons.ranged.RangedAbilities;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.ShotDamage;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * What the tooltip, the Codex and JEI say of the bows and crossbows: the tooltip's numbers are a real shot's, every number in
 * a text is the code's, and no text still speaks as if arrows did not count. The language files are the generated ones.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RangedTextTests {
    private RangedTextTests() {}

    static final String TEXT = "d1_text";
    private static final String T = "tooltip.celestialascent.", W = GuideBook.PREFIX + "weapons.", JEI = "jei.celestialascent.info.";
    private static final List<WeaponKind> RANGED = List.of(WeaponKind.BOW, WeaponKind.CROSSBOW);

    private static ItemStack weapon(SetId set, WeaponKind kind, int stage) {
        return BuildTestKit.at(Weapons.get(set, kind).get(), stage);
    }

    // ------------------------------------------------------------------ the tooltip

    /** A line's texts with a key: its own, its arguments' and its parts'. */
    private static List<TranslatableContents> parts(Component c) {
        List<TranslatableContents> out = new ArrayList<>();
        if (c.getContents() instanceof TranslatableContents t) {
            out.add(t);
            for (Object arg : t.getArgs()) if (arg instanceof Component in) out.addAll(parts(in));
        }
        for (Component in : c.getSiblings()) out.addAll(parts(in));
        return out;
    }

    private static List<TranslatableContents> parts(List<Component> lines) {
        return lines.stream().flatMap(l -> parts(l).stream()).toList();
    }

    /** The two numbers of the tooltip's line about a shot, damage and seconds, decimals as "1.5"; null without exactly one such line. */
    private static List<String> shot(List<Component> lines, WeaponKind kind) {
        List<TranslatableContents> found = parts(lines).stream().filter(t -> t.getKey().equals(T + "shot." + kind.key)).toList();
        return found.size() != 1 ? null : Arrays.stream(found.get(0).getArgs()).map(a -> a instanceof Component c && c.getContents() instanceof TranslatableContents d
                ? d.getArgs()[0] + "." + Arrays.stream(d.getArgs()).skip(1).map(String::valueOf).collect(Collectors.joining()) : String.valueOf(a)).toList();
    }

    private static List<Component> tooltip(GameTestHelper h, ItemStack s, TooltipFlag flag) {
        return s.getTooltipLines(Item.TooltipContext.of(h.getLevel()), null, flag);
    }

    /**
     * Every bow and crossbow says on its first page, once, what a full shot deals and how long it takes to draw or load; the
     * page behind Shift does not repeat it. There is no line about attack damage or attack speed: as a club it is a bare hand.
     * A melee weapon has no such line.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void theTooltipSaysWhatAShotDoes(GameTestHelper h) {
        for (SetId set : SetId.values()) for (int stage = 1; stage <= 5; stage++) {
            for (WeaponKind kind : RANGED) {
                ItemStack s = weapon(set, kind, stage);
                String what = set + " " + kind + " " + stage;
                List<Component> page = tooltip(h, s, TooltipFlag.NORMAL);
                CoreTests.eq(h, List.of(String.valueOf(RangedValues.damage(set, kind, stage)), kind == WeaponKind.BOW ? "1" : "1.5"), shot(page, kind), what);
                h.assertTrue(parts(page).stream().noneMatch(t -> t.getKey().startsWith("attribute.") || t.getKey().startsWith("item.modifiers.")),
                        what + ": no attack damage, no attack speed: " + page);
                if (stage > 1) h.assertTrue(shot(tooltip(h, s, BuildTestKit.SHIFT), kind) == null, what + ": not again behind Shift");
            }
            for (WeaponKind kind : List.of(WeaponKind.SWORD, WeaponKind.BATTLEAXE, WeaponKind.MULTITOOL)) {
                List<Component> page = tooltip(h, weapon(set, kind, stage), TooltipFlag.NORMAL);
                h.assertTrue(parts(page).stream().noneMatch(t -> t.getKey().startsWith(T + "shot.")), set + " " + kind + " shoots nothing: " + page);
                h.assertTrue(parts(page).stream().anyMatch(t -> t.getKey().startsWith("attribute.")), set + " " + kind + " keeps its attack damage: " + page);
            }
        }
        h.succeed();
    }

    /**
     * The line's numbers are a real shot's: what it takes off a target without armour, and the ticks of a full draw or load,
     * with the weapon's own Power, Quick Charge, Taut String, Heavy Bolt, Quick Crank and the First Ascendant's splitters.
     * What depends on the target or the shooter is left out: a conditional perk or splitter and Celestial Bane change nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void theTooltipsShotIsARealOne(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, new Vec3(7.5, 2, 8.5));
        try {
            for (WeaponKind kind : RANGED) {
                boolean bow = kind == WeaponKind.BOW;
                PerkId damage = bow ? PerkId.TAUT_STRING : PerkId.HEAVY_BOLT;
                List<ItemStack> weapons = List.of(weapon(SetId.TITAN, kind, 1), weapon(SetId.IMPERIAL, kind, 3), weapon(SetId.ASCENDANT, kind, 5),
                        BuildTestKit.piece(Weapons.get(SetId.STELLAR, kind).get(), 2, damage),
                        BuildTestKit.sockets(weapon(SetId.VOID, kind, 4), "first_ascendant", "first_ascendant"),
                        BuildTestKit.sockets(BuildTestKit.piece(Weapons.get(SetId.TITAN, kind).get(), 5, damage), "first_ascendant", "astral_seraph", "first_ascendant"));
                for (ItemStack plain : weapons) for (boolean enchanted : new boolean[]{false, true}) {
                    ItemStack s = plain.copy();
                    if (enchanted) {
                        if (bow) ShotTestKit.enchant(h, s, Enchantments.POWER, 5);
                        else ShotTestKit.enchant(h, ShotTestKit.enchant(h, s, Enchantments.POWER, 3), Enchantments.QUICK_CHARGE, 2);
                    }
                    List<String> line = shot(tooltip(h, s, TooltipFlag.NORMAL), kind);
                    String what = s + " " + s.getComponentsPatch() + ": " + line;
                    BuildTestKit.hold(p, s);
                    GearScoreTests.near(h, ShotTestKit.fullTicks(p, s) / 20.0, Double.parseDouble(line.get(1)), 0, what + ", the seconds");
                    ShotTestKit.forget(p);
                    GearScoreTests.near(h, ShotTestKit.damage(ShotTestKit.shoot(h, p, s), target), Double.parseDouble(line.get(0)), 0.006, what + ", the damage");
                    ShotTestKit.arrows(h, p).forEach(Entity::discard);
                }
                ItemStack plain = weapon(SetId.TITAN, kind, 5), more = BuildTestKit.sockets(BuildTestKit.piece(Weapons.get(SetId.TITAN, kind).get(), 5,
                        bow ? PerkId.EAGLE_EYE : PerkId.ARMOR_PIERCER, bow ? PerkId.COMET_ARROW : PerkId.SIEGE_BOLT), "sun_herald", "astral_seraph");
                ShotTestKit.enchant(h, more, Enchants.CELESTIAL_BANE, 5);
                CoreTests.eq(h, shot(tooltip(h, plain, TooltipFlag.NORMAL), kind), shot(tooltip(h, more, TooltipFlag.NORMAL), kind), kind + ": nothing that depends on the target");
            }
            ItemStack crank = BuildTestKit.piece(Weapons.get(SetId.TITAN, WeaponKind.CROSSBOW).get(), 2, PerkId.QUICK_CRANK);
            List<String> line = shot(tooltip(h, crank, TooltipFlag.NORMAL), WeaponKind.CROSSBOW);
            GearScoreTests.near(h, RangedValues.loadTicks(crank, null) / 20.0, Double.parseDouble(line.get(1)), 0, "Quick Crank's load");
            h.assertTrue(Double.parseDouble(line.get(1)) < 1.5, "faster than without it: " + line);
            // chosen for the next stage, a perk does nothing yet
            ItemStack pending = BuildTestKit.perks(weapon(SetId.TITAN, WeaponKind.CROSSBOW, 1), PerkOption.B);
            CoreTests.eq(h, "1.5", shot(tooltip(h, pending, TooltipFlag.NORMAL), WeaponKind.CROSSBOW).get(1), "a pending Quick Crank");
        } finally {
            target.discard();
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ the numbers in the texts

    /** A number as a text writes it: at most two decimals, German with a comma. */
    private static String num(double v, boolean german) {
        return rounded(v, 2, german);
    }

    /** "3.6": a shot's damage from Celestial Bane, to one decimal. */
    private static String tenths(double v, boolean german) {
        return rounded(v, 1, german);
    }

    private static String rounded(double v, int decimals, boolean german) {
        String s = BigDecimal.valueOf(v).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return german ? s.replace('.', ',') : s;
    }

    private static String pct(double share, boolean german) {
        return num(share * 100, german) + (german ? " %%" : "%%");
    }

    /** "24 / 32 / 40 / 48 / 56". */
    private static String row(IntToDoubleFunction stage, boolean german) {
        return IntStream.rangeClosed(1, Stages.MAX_STAGE).mapToObj(st -> num(stage.applyAsDouble(st), german)).collect(Collectors.joining(" / "));
    }

    private static void need(List<String> problems, String what, String text, String... parts) {
        for (String part : parts) if (!text.contains(part)) problems.add(what + " says \"" + part + "\": " + text);
    }

    /** The text width of a Codex page (GuideScreen.PAGE_W, which only the client has). */
    private static final int PAGE_W = 124;
    private static final List<List<String>> NAMES = List.of(List.of("Titan", "Imperial", "Stellar", "Void", "Ascendant"),
            List.of("Titan", "Imperial", "Stellar", "Leere", "Aufstieg"));

    /**
     * The weapons chapter's part about bows and crossbows, English and German, against the code: the damage of a full shot of
     * every set at every stage, and the other weapons' at stage I; how long a draw and a load take, the walk while
     * drawing, the gap after a bolt, a bolt on a player, Power's and Celestial Bane's damage; the Ender Arrow's reach and
     * cooldown and Void's healing at every stage.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void theCodexSaysTheShotsNumbers(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (boolean de : new boolean[]{false, true}) {
            Map<String, String> lang = GuideTests.langFile(de ? "de_de" : "en_us");
            String l = de ? "German " : "English ", damage = lang.getOrDefault(W + "ranged.damage", ""), stats = lang.getOrDefault(W + "stats", ""),
                    text = lang.getOrDefault(W + "ranged.text", ""), own = lang.getOrDefault(W + "ranged.weapon", ""), abilities = lang.getOrDefault(W + "ranged.abilities", "");
            int bows = damage.indexOf(de ? "Bogen:\n" : "Bow:\n"), crossbows = damage.indexOf(de ? "Armbrust:\n" : "Crossbow:\n");
            h.assertTrue(bows >= 0 && crossbows > bows, l + "damage table, first the bow's (run runData?): " + damage);
            for (SetId set : SetId.values()) {
                String name = NAMES.get(de ? 1 : 0).get(set.ordinal());
                for (WeaponKind kind : List.of(WeaponKind.BOW, WeaponKind.CROSSBOW)) {
                    // the numbers stay together: the set's name on one line of the page, all five of them on the next
                    String numbers = row(st -> RangedValues.damage(set, kind, st), de).replace(' ', Units.NO_BREAK), entry = name + " " + numbers;
                    need(problems, l + kind.key + " table", kind == WeaponKind.BOW ? damage.substring(bows, crossbows) : damage.substring(crossbows), "\n" + entry);
                    if (FontWidths.width(numbers) > PAGE_W || FontWidths.lines(entry, PAGE_W) != 2) problems.add(l + kind.key + " table's row takes two lines: " + entry);
                }
                WeaponTier tier = WeaponTier.of(set);
                need(problems, l + "stage I table", stats, "\n" + name + " " + tier.damage(WeaponKind.SWORD) + " / " + tier.damage(WeaponKind.BATTLEAXE) + " / " + tier.damage(WeaponKind.MULTITOOL)
                        + (set == SetId.ASCENDANT ? " (" : "\n"));
            }
            String draw = num(RangedValues.DRAW / 20.0, de) + " s", load = num(RangedValues.LOAD / 20.0, de) + " s", gap = num(RangedValues.BOLT_GAP / 20.0, de) + " s",
                    walk = pct(RangedValues.DRAW_WALK, de), vanilla = pct(RangedValues.USE_WALK, de), player = pct(RangedValues.PLAYER_BOLT, de);
            if (de) {
                need(problems, l + "text", text, "nach " + draw + " voll gespannt", "nach " + load + " geladen", "mit " + walk + " deines Tempos", "nur mit " + vanilla,
                        "dauert es " + gap + " bis zum nächsten", "nur " + player + " seines Schadens");
            } else {
                need(problems, l + "text", text, "A full draw takes " + draw, "loading a crossbow " + load, "at " + walk + " of your speed", "at " + vanilla,
                        "the next one waits " + gap, "deals " + player + " of its damage to a player");
            }
            String arrow = tenths(Enchants.BANE_DAMAGE * RangedValues.factor(WeaponKind.BOW), de), bolt = tenths(Enchants.BANE_DAMAGE * RangedValues.factor(WeaponKind.CROSSBOW), de);
            need(problems, l + "enchantments", own, num(ShotDamage.POWER, de) + (de ? " Schaden pro Stufe" : " damage per level"),
                    de ? "einem Pfeil " + arrow + " und einem Bolzen " + bolt + " pro Stufe" : "adds " + arrow + " per level to an arrow and " + bolt + " to a bolt");
            need(problems, l + "sword's Bane", lang.get(W + "enchantments.list"), "+" + num(Enchants.BANE_DAMAGE, de) + (de ? " Schaden pro Stufe" : " damage per level"));
            need(problems, l + "abilities", abilities, (de ? "bis zu " : "up to ") + row(RangedAbilities::enderRange, de) + (de ? " Blöcke" : " blocks"),
                    (de ? "Abklingzeit " : "cooldown ") + row(st -> WeaponAbilities.enderCooldown(st) / 20.0, de) + " s",
                    (de ? "nur " : "only ") + row(st -> RangedAbilities.voidHeal(st) * 100, de) + (de ? " %%" : "%%"));
            // what stays as in the vanilla game, and what these crossbows do not load
            need(problems, l + "vanilla part", lang.getOrDefault(W + "ranged.vanilla", ""), "Enderman", "Wither", de ? "Enderdrachen" : "Ender Dragon", de ? "Feuerwerksraketen" : "fireworks");
        }
        CoreTests.eq(h, List.of(), problems, "the Codex on bows and crossbows");
        h.succeed();
    }

    /** No text shows a number's name in the place of the number, and both languages have the same entries with the same arguments. */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void everyNumberIsFilledIn(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (Map<String, String> lang : List.of(en, de)) {
            for (Map.Entry<String, String> e : lang.entrySet()) h.assertFalse(e.getValue().matches("(?s).*[{}].*"), e.getKey() + ": " + e.getValue());
        }
        for (String key : List.of(T + "shot.bow", T + "shot.crossbow", JEI + "bow", JEI + "crossbow", W + "ranged", W + "ranged.text", W + "ranged.damage", W + "ranged.weapon",
                W + "ranged.abilities", W + "ranged.vanilla")) {
            h.assertFalse(en.getOrDefault(key, "").isBlank() || de.getOrDefault(key, "").isBlank(), "both languages have " + key + " (run runData?)");
            CoreTests.eq(h, LangGenDe.argCount(en.get(key)), LangGenDe.argCount(de.get(key)), "the same arguments: " + key);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ what a text may not say any more

    /** The texts that speak of melee, and rightly: what only a blow does, or whom it hits. */
    private static final Set<String> MELEE = Set.of("perk.celestialascent.lifesteal.desc", "guide.celestialascent.builds.perks.chestplate.list",
            "socket.celestialascent.nebula_leviathan.armor", "guide.celestialascent.builds.sockets.armor.list");

    /**
     * Arrows and bolts of these weapons count like a sword's hits, so no text says that projectiles do not, or speaks of
     * "melee" where they do; five kinds of weapon are not three; a hit ignores a share of the armour, it is not a share of the
     * hits that ignores it all.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void noTextLeavesTheArrowsOut(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (String file : List.of("en_us", "de_de")) {
            Map<String, String> lang = GuideTests.langFile(file);
            Set<String> melee = new TreeSet<>();
            for (Map.Entry<String, String> e : lang.entrySet()) {
                String text = e.getValue().toLowerCase(Locale.ROOT);
                if (text.contains("melee") || text.contains("nahkampf")) melee.add(e.getKey());
                for (String wrong : List.of("not projectiles", "keine geschosse", "three weapons", "drei eigene waffen", "all three of them", "waffen, alle drei", "of hits ignore",
                        "of each hit ignores", "%% jedes treffers", "%% ignorieren rüstung")) {
                    if (text.contains(wrong)) problems.add(file + " " + e.getKey() + ": \"" + wrong + "\"");
                }
            }
            CoreTests.eq(h, new TreeSet<>(MELEE), melee, file + ": the texts that speak of melee");
            // where one must be named: who counts for a boss's weakness, for the gear score, for a perk and a splitter
            for (String key : List.of(W + "counters.text", JEI + "weaknesses", GuideBook.PREFIX + "difficulty.gear.text", GuideBook.PREFIX + "difficulty.gear.score",
                    GuideBook.PREFIX + "builds.perks.text", GuideBook.PREFIX + "builds.sockets.text", W + "intro", W + "forge.text", W + "evolution.text", W + "evolution.gains",
                    W + "evolution.builds", W + "oil.text", JEI + "weapons", JEI + "celestial_oil")) {
                String text = lang.get(key).toLowerCase(Locale.ROOT);
                if (!text.contains(file.equals("en_us") ? "crossbow" : "armbr")) problems.add(file + " " + key + " names the crossbow: " + lang.get(key));
            }
        }
        CoreTests.eq(h, List.of(), problems, "texts that leave the arrows out");
        h.succeed();
    }

    /** The bursts deal their share of the weapon's own damage, as the axe's do, not of the hit that sets them off; no bow's or crossbow's perk speaks of "its damage". */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void aBurstIsAShareOfTheWeapon(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (boolean de : new boolean[]{false, true}) {
            Map<String, String> lang = GuideTests.langFile(de ? "de_de" : "en_us");
            need(problems, "Comet Arrow", lang.get(PerkId.COMET_ARROW.descKey()), pct(PerkValues.COMET, de) + (de ? " des Bogenschadens" : " of the bow's damage"));
            need(problems, "Blast Bolt", lang.get(PerkId.BLAST_BOLT.descKey()), pct(PerkValues.BLAST_BOLT, de) + (de ? " des Armbrustschadens" : " of the crossbow's damage"));
            for (PerkKind kind : List.of(PerkKind.BOW, PerkKind.CROSSBOW)) for (PerkId id : PerkId.of(kind)) {
                String text = lang.get(id.descKey());
                if (text.contains("its damage") || text.contains("seines Schadens")) problems.add(id + ": " + text);
            }
        }
        CoreTests.eq(h, List.of(), problems, "whose damage a perk's share is of");
        h.succeed();
    }

    /** Void's line: each hit ignores that share of the armour, in the tooltip and in the Codex. */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void everyHitIgnoresAShareOfTheArmor(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        List<String> problems = new ArrayList<>();
        need(problems, "the tooltip", en.get(T + "ability.void"), "hits ignore %s%% of the armor");
        need(problems, "the German tooltip", de.get(T + "ability.void"), "Treffer ignorieren %s %% der Rüstung");
        need(problems, "the Codex", en.get(W + "abilities.list"), "every hit ignores " + row(st -> Math.round(WeaponAbilities.voidPierce(st) * 100), false) + "%% of the target's armor");
        need(problems, "the German Codex", de.get(W + "abilities.list"), "Jeder Treffer ignoriert " + row(st -> Math.round(WeaponAbilities.voidPierce(st) * 100), true) + " %% der Rüstung des Ziels");
        CoreTests.eq(h, List.of(), problems, "Void");
        h.succeed();
    }

    /** No German text says "Splitter" alone: there are two, the Aufstiegssplitter and the Titanensplitter (a Titan Shard). */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void aSplitterHasItsWholeName(GameTestHelper h) {
        List<String> alone = new ArrayList<>();
        Map<String, String> de = GuideTests.langFile("de_de");
        for (Map.Entry<String, String> e : de.entrySet()) {
            if (e.getValue().matches("(?s).*\\bSplittern?\\b.*")) alone.add(e.getKey() + ": " + e.getValue());
        }
        CoreTests.eq(h, List.of(), alone, "German texts with \"Splitter\" alone");
        h.succeed();
    }

    // ------------------------------------------------------------------ JEI and the station

    /**
     * JEI's own page of a bow and of a crossbow, English and German: what it says in numbers is the code's. And the stations
     * show every step of the ten weapons: the forging of each set's from the one before, and each of its four evolutions.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXT)
    public static void jeiTellsOfBowsAndCrossbows(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (boolean de : new boolean[]{false, true}) {
            Map<String, String> lang = GuideTests.langFile(de ? "de_de" : "en_us");
            String bow = lang.getOrDefault(JEI + "bow", ""), crossbow = lang.getOrDefault(JEI + "crossbow", "");
            need(problems, "bow", bow, num(RangedValues.DRAW / 20.0, de) + " s", pct(RangedValues.DRAW_WALK, de).replace("%%", "%"), "Enderman");
            need(problems, "crossbow", crossbow, num(RangedValues.LOAD / 20.0, de) + " s", num(RangedValues.BOLT_GAP / 20.0, de) + " s", pct(RangedValues.PLAYER_BOLT, de).replace("%%", "%"),
                    "Enderman", de ? "Feuerwerksraketen" : "fireworks");
            for (String key : List.of("bow", "crossbow", "weapons", "weaknesses", "celestial_oil")) {
                if (lang.getOrDefault(JEI + key, "").contains("%%")) problems.add(JEI + key + ": JEI shows its text as it is, with one %");
            }
        }
        CoreTests.eq(h, List.of(), problems, "JEI on bows and crossbows");
        for (SetId set : SetId.values()) for (WeaponKind kind : RANGED) {
            Item item = Weapons.get(set, kind).get();
            Set<Integer> reached = new HashSet<>();
            boolean forged = false;
            for (StationType type : StationType.all()) for (StationRecipe r : type.recipes) for (StationRecipe.Example e : r.examples().get()) {
                if (!e.result().is(item)) continue;
                if (e.base().is(item)) reached.add(Stages.stage(e.result()));
                else forged = true;
            }
            h.assertTrue(forged, item + ": a station's page forges it");
            h.assertTrue(reached.containsAll(Set.of(2, 3, 4, 5)), item + ": a page for each evolution: " + reached);
        }
        h.succeed();
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossScenePayload;
import com.celestialascent.boss.BossStagePayload;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossInfo;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What players see of a tier (B2a spec §1): the bar's numeral after the name and the star, the payloads' fields, the
 * texts; and what an operator sees ({@code /celestialascent boss info}'s tier line, Task 12 amendment).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionBarTests {
    private AscensionBarTests() {}

    static final String BAR = "b2a_bar";
    /** Switches tiers off in the config: a batch of its own, the config put back after it. */
    static final String BAR_CONFIG = "b2a_bar_config";

    static final String INFO_TIER = "message.celestialascent.boss_info_tier";
    static final String INFO_TIER_OFF = "message.celestialascent.boss_info_tier_off";

    /** The stage payload carries the tier and the rage flag with the three other flags, in every combination. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void stagePayloadCarriesTierAndRage(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int flags = 0; flags < 16; flags++) {
            for (int tier = 1; tier <= AscensionTier.MAX; tier++) {
                BossStagePayload m = new BossStagePayload(UUID.randomUUID(), frost, 2, 0x7FE6F5, (flags & 1) != 0, (flags & 2) != 0,
                        (flags & 4) != 0, tier, (flags & 8) != 0);
                ByteBuf buf = Unpooled.buffer();
                BossStagePayload.STREAM_CODEC.encode(buf, m);
                CoreTests.eq(h, m, BossStagePayload.STREAM_CODEC.decode(buf), "round trip, flags " + flags + ", tier " + tier);
                CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
                buf.release();
            }
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void scenePayloadCarriesTheTier(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int tier = 1; tier <= AscensionTier.MAX; tier++) {
            BossScenePayload m = new BossScenePayload(42, frost, BossScene.INTRO.ordinal(), 0, 120, tier);
            ByteBuf buf = Unpooled.buffer();
            BossScenePayload.STREAM_CODEC.encode(buf, m);
            CoreTests.eq(h, m, BossScenePayload.STREAM_CODEC.decode(buf), "round trip, tier " + tier);
            CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
            buf.release();
        }
        h.succeed();
    }

    /**
     * The intro card's line as the spec writes it ("Tier IV · Besieging" / "Stufe IV · Bedrängend"), the costs' texts and
     * the operator's tier lines, in both languages.
     */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierTextsAreTranslated(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        List<String> enNames = List.of("Empowered", "Unbound", "Besieging", "Relentless");
        List<String> deNames = List.of("Erstarkt", "Entfesselt", "Bedrängend", "Unerbittlich");
        for (AscensionTier t : AscensionTier.values()) {
            if (t == AscensionTier.I) continue;
            CoreTests.eq(h, enNames.get(t.number - 2), en.get(t.nameKey()), "English name of " + t + " (run runData?)");
            CoreTests.eq(h, deNames.get(t.number - 2), de.get(t.nameKey()), "German name of " + t);
        }
        CoreTests.eq(h, "Tier IV · Besieging", String.format(en.getOrDefault("ascension.celestialascent.tier_line", ""), "IV",
                en.get(AscensionTier.IV.nameKey())), "the English intro line");
        CoreTests.eq(h, "Stufe IV · Bedrängend", String.format(de.getOrDefault("ascension.celestialascent.tier_line", ""), "IV",
                de.get(AscensionTier.IV.nameKey())), "the German intro line");
        CoreTests.eq(h, "Tier I", String.format(en.getOrDefault("ascension.celestialascent.tier_plain", ""), "I"), "English tier I");
        CoreTests.eq(h, "Stufe I", String.format(de.getOrDefault("ascension.celestialascent.tier_plain", ""), "I"), "German tier I");
        for (String key : List.of("cost.none", "cost.seal", "cost.seals", "cost.splitter", "cost.splitters")) {
            h.assertTrue(en.containsKey("ascension.celestialascent." + key) && de.containsKey("ascension.celestialascent." + key),
                    "both languages have " + key);
        }
        CoreTests.eq(h, "3 Aufstiegssplitter", String.format(de.getOrDefault("ascension.celestialascent.cost.splitters", ""), 3),
                "German splitters: the full word (Splitter alone is the Titanensplitter)");
        for (String key : List.of(INFO_TIER, INFO_TIER_OFF)) {
            h.assertTrue(en.containsKey(key) && de.containsKey(key), "both languages have " + key);
        }
        h.succeed();
    }

    /** The vanilla bar's name: the numeral after the name and after the Finale star; nothing at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = BAR)
    public static void barNameCarriesTheTier(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.forPreset(Preset.STANDARD));
        String plain = boss.barName().getString();
        h.assertFalse(plain.endsWith(" I"), "tier I shows no numeral: " + plain);
        boss.setAscensionTier(AscensionTier.IV);
        String four = boss.barName().getString();
        h.assertTrue(four.endsWith(" IV"), "tier IV after the name: " + four);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        String star = boss.barName().getString();
        h.assertTrue(star.endsWith(" ✦ IV"), "the numeral after the Finale star: " + star);
        boss.discard();
        h.succeed();
    }

    /** The tier numerals among the bar name's parts (" IV" is one part, whatever stage name follows it). */
    static List<String> numerals(Component barName) {
        List<String> out = new ArrayList<>();
        for (Component s : barName.getSiblings()) {
            for (AscensionTier t : AscensionTier.values()) if (s.getString().equals(" " + t.roman())) out.add(t.roman());
        }
        return out;
    }

    /** Whether {@code c} or any of its arguments and siblings is a translation of {@code key}. */
    static boolean hasKey(Component c, String key) {
        if (c.getContents() instanceof TranslatableContents t) {
            if (t.getKey().equals(key)) return true;
            for (Object a : t.getArgs()) if (a instanceof Component ac && hasKey(ac, key)) return true;
        }
        for (Component s : c.getSiblings()) if (hasKey(s, key)) return true;
        return false;
    }

    /** The first of {@code lines} that is (or holds) a translation of {@code key}, or null. */
    static @Nullable Component lineWith(List<Component> lines, String key) {
        for (Component c : lines) if (hasKey(c, key)) return c;
        return null;
    }

    /** {@code /celestialascent boss info} at the boss, as an operator; what it says. */
    static List<String> runInfo(GameTestHelper h, FrostTitan boss) {
        List<String> said = new ArrayList<>();
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { said.add(c.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        CommandSourceStack src = new CommandSourceStack(sink, boss.position(), Vec2.ZERO, h.getLevel(), 4, "b2a",
                Component.literal("b2a"), h.getLevel().getServer(), null);
        h.getLevel().getServer().getCommands().performPrefixedCommand(src, "celestialascent boss info");
        return said;
    }

    /**
     * The operator command names the tier that acts with its name ("Tier IV · Besieging"), right after the preset line,
     * whose values carry it (health x1.60, damage x1.75); tier I is named too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BAR)
    public static void bossInfoNamesTheTier(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            boss.retune(BossTuning.forPreset(Preset.STANDARD));
            List<Component> lines = BossInfo.lines(boss);
            Component one = lineWith(lines, INFO_TIER);
            h.assertTrue(one != null && hasKey(one, "ascension.celestialascent.tier_plain"), "tier I is named: " + lines);
            boss.setAscensionTier(AscensionTier.IV);
            lines = BossInfo.lines(boss);
            Component four = lineWith(lines, INFO_TIER);
            h.assertTrue(four != null, "a tier line: " + lines);
            h.assertTrue(hasKey(four, "ascension.celestialascent.tier_line") && hasKey(four, AscensionTier.IV.nameKey())
                    && four.getString().contains("IV"), "tier IV with its name: " + four);
            h.assertTrue(lineWith(lines, INFO_TIER_OFF) == null, "tiers on: no stored tier besides");
            int at = lines.indexOf(four);
            h.assertTrue(at > 0 && lines.get(at - 1).getString().startsWith("preset: standard | health x1.60, damage x1.75"),
                    "right after the preset line, whose values carry the tier: " + lines.get(Math.max(0, at - 1)).getString());
            CoreTests.eq(h, lines.stream().map(Component::getString).toList(), runInfo(h, boss), "the command says the same lines");
        } finally {
            boss.discard();
        }
        h.succeed();
    }

    /**
     * Tiers switched off (ascension.enabled) at the next scaling update: the bar drops its numeral and its rage's red, the
     * payload follows, and the operator command names the tier that acts (I) and the one the boss keeps (V). Switched on
     * again, both come back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BAR_CONFIG)
    public static void tierSwitchRenamesTheBarAndTheInfo(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            boss.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the nick back
            boss.setAscensionTier(AscensionTier.V);
            boss.setHealth(boss.getMaxHealth() * 0.24f);
            RageTests.nick(boss);
            h.assertTrue(boss.rage(), "rage at tier V");
            CoreTests.eq(h, List.of("V"), numerals(boss.barName()), "tier V on the bar: " + boss.barName().getString());
            CoreTests.eq(h, BossEvent.BossBarColor.RED, boss.barColorNow(), "red in rage");

            ModConfig.ASCENSION_ENABLED.set(false);
            boss.rescaleNow();
            h.assertFalse(boss.rage(), "no rage while tiers are off");
            CoreTests.eq(h, List.of(), numerals(boss.barName()), "no numeral while tiers are off: " + boss.barName().getString());
            h.assertTrue(boss.barColorNow() != BossEvent.BossBarColor.RED, "its own colour again: " + boss.barColorNow());
            List<Component> lines = BossInfo.lines(boss);
            Component both = lineWith(lines, INFO_TIER_OFF);
            h.assertTrue(both != null && lineWith(lines, INFO_TIER) == null, "the tier that acts and the one it keeps: " + lines);
            TranslatableContents t = (TranslatableContents) both.getContents();
            h.assertTrue(t.getArgs().length == 2 && t.getArgs()[0] instanceof Component active && t.getArgs()[1] instanceof Component kept
                    && hasKey(active, "ascension.celestialascent.tier_plain") && hasKey(kept, AscensionTier.V.nameKey()),
                    "acts at I, keeps V: " + both);

            ModConfig.ASCENSION_ENABLED.set(true);
            boss.rescaleNow();
            h.assertTrue(boss.rage(), "its rage back");
            CoreTests.eq(h, List.of("V"), numerals(boss.barName()), "tier V back on the bar: " + boss.barName().getString());
            CoreTests.eq(h, BossEvent.BossBarColor.RED, boss.barColorNow(), "red again");
        } finally {
            restoreConfig(h.getLevel());
            boss.discard();
        }
        h.succeed();
    }

    @AfterBatch(batch = BAR_CONFIG)
    public static void restoreConfig(ServerLevel level) {
        AscensionWiringTests.restoreConfig(level);
    }
}

package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.titans.FrostTitan;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * What players see of B1 (spec §3): the chat line, the boss bar's star, the operator command. Every test that depends on
 * who stands near the boss has a batch of its own: other tests' players would count as its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DifficultyVisibilityTests {
    private DifficultyVisibilityTests() {}

    static final String ADAPTS = "message.celestialascent.boss_adapts";

    /** The last system message with that key a test player was sent (its connection keeps every packet), or null. */
    static @Nullable Component sent(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return null;
        Component last = null;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) last = chat.content();
        }
        return last;
    }

    /** A multiplier as the English line shows it: one decimal, rounded half up. */
    private static String oneDecimal(double v) {
        long tenths = Math.round(v * 10);
        return tenths / 10 + "." + tenths % 10;
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat")
    public static void chatLineReachesTheParticipants(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        GearScaling.Multipliers m = boss.gearMultipliers();
        h.assertTrue(m.health() > 1.05, "the scaling applies");
        Component line = sent(p, ADAPTS);
        h.assertTrue(line != null, "the participant got the line");
        // the server has the English file loaded: the line as an English client renders it, the decimals included (this
        // proves the %1$d of the decimal and the nested name with its article resolve)
        CoreTests.eq(h, "The Frost Titan adapts to your gear: health ×" + oneDecimal(m.health()) + ", damage ×" + oneDecimal(m.damage()),
                line.getString(), "the English line");
        CoreTests.eq(h, TextColor.fromRgb(boss.stageColor()), line.getStyle().getColor(), "in the boss's colour");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat_off")
    public static void chatLineOffWithShowScalingFalse(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT.withShowScaling(false));
        h.assertTrue(boss.gearMultipliers().health() > 1.05, "the scaling applies");
        h.assertTrue(sent(p, ADAPTS) == null, "showScaling = false: no line");
        // switched back on, the first line still comes: with the switch off the notice was never marked as said
        boss.retune(BossTuning.DEFAULT);
        h.assertTrue(sent(p, ADAPTS) != null, "showScaling on again: the line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat_quiet")
    public static void noChatLineWithoutScaling(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        boss.retune(BossTuning.DEFAULT);
        h.assertTrue(sent(p, ADAPTS) == null, "a bare player: x1, no line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** A minor boss (an add of another boss's fight) skips the gear scaling, so it never says it adapts (spec §2). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat_minor")
    public static void noChatLineFromAMinorBoss(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.setMinorBoss(true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        CoreTests.eq(h, GearScaling.Multipliers.NONE, boss.gearMultipliers(), "a minor boss: x1");
        h.assertTrue(sent(p, ADAPTS) == null, "a minor boss: no line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineIsTranslated(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, "%s adapts to your gear: health ×%s, damage ×%s", en.get(ADAPTS), "English (run runData?)");
        CoreTests.eq(h, "%s passt sich eurer Ausrüstung an: Lebenspunkte ×%s, Schaden ×%s", de.get(ADAPTS), "German");
        // two ints, the whole and the tenth (Minecraft reads %1$d as %1$s when it loads a language file)
        CoreTests.eq(h, "%1$d.%2$d", en.get("message.celestialascent.decimal"), "English decimal point");
        CoreTests.eq(h, "%1$d,%2$d", de.get("message.celestialascent.decimal"), "German decimal comma");
        for (String b : BossReference.BOSSES) {
            String key = "boss.celestialascent." + b + ".the";
            h.assertTrue(en.getOrDefault(key, "").startsWith("The "), "English name with its article: " + key);
            String d = de.getOrDefault(key, "");
            h.assertTrue(d.startsWith("Der ") || d.startsWith("Das ") || d.startsWith("Die "), "German name with its article: " + key);
        }
        h.succeed();
    }
}

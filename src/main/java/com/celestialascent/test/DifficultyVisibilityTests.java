package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossStagePayload;
import com.celestialascent.boss.difficulty.BossCommands;
import com.celestialascent.boss.difficulty.BossInfo;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.titans.FrostTitan;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

    /** The payload carries the finale flag with the other two, in every combination. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void stagePayloadCarriesTheFinaleFlag(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int flags = 0; flags < 8; flags++) {
            BossStagePayload m = new BossStagePayload(UUID.randomUUID(), frost, 2, 0x7FE6F5, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                    1, false);
            ByteBuf buf = Unpooled.buffer();
            BossStagePayload.STREAM_CODEC.encode(buf, m);
            CoreTests.eq(h, m, BossStagePayload.STREAM_CODEC.decode(buf), "round trip, flags " + flags);
            CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload, flags " + flags);
            buf.release();
        }
        h.succeed();
    }

    /** Under Finale the boss bar names the boss with a star; under every other preset it is unchanged. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_bar")
    public static void finaleMarksTheBossBar(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        h.assertTrue(boss.finaleMarked(), "finale marks the bar");
        h.assertTrue(boss.barName().getString().contains("\u2726"), "the bar's name has the star: " + boss.barName().getString());
        boss.retune(BossTuning.forPreset(Preset.RELAXED));
        h.assertFalse(boss.finaleMarked(), "relaxed does not");
        h.assertFalse(boss.barName().getString().contains("\u2726"), "nor its name");
        boss.discard();
        h.succeed();
    }

    private static CommandSourceStack source(GameTestHelper h, Vec3 at, List<String> said, int level) {
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { said.add(c.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(sink, at, Vec2.ZERO, h.getLevel(), level, "b1", Component.literal("b1"), h.getLevel().getServer(), null);
    }

    /** The operator command names the preset, the values, each participant's scores and ratios, and the safety net. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_info")
    public static void bossInfoNamesPresetGearAndNet(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, false);
        boss.retune(BossTuning.DEFAULT.withReferenceGear(2.0));
        List<String> lines = BossInfo.lines(boss).stream().map(Component::getString).toList();
        String all = String.join("\n", lines);
        for (String part : List.of("celestialascent:frost_titan", "preset: standard", "gear scaling 0.50", "min fight 40%",
                "reference gear x2.00", "player " + p.getScoreboardName() + ": offense", "against its reference gear x2.00",
                "before reference gear", "safety net: lost", "left now")) {
            h.assertTrue(all.contains(part), "info shows \"" + part + "\":\n" + all);
        }
        List<String> said = new ArrayList<>();
        h.getLevel().getServer().getCommands().performPrefixedCommand(source(h, boss.position(), said, 4), "celestialascent boss info");
        CoreTests.eq(h, lines, said, "the command says the same lines");
        List<String> denied = new ArrayList<>();
        h.getLevel().getServer().getCommands().performPrefixedCommand(source(h, boss.position(), denied, 1), "celestialascent boss info");
        h.assertTrue(!denied.isEmpty() && denied.get(0).toLowerCase().contains("unknown or incomplete command"), "a non-operator gets the unknown-command failure: " + denied);
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** The nearest boss is a main boss before a nearer minor one; a minor boss alone says it has no net and no scaling. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_info_guard")
    public static void bossInfoPrefersMainBossOverGuard(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        SentinelConstruct guard = null;
        try {
            guard = h.spawn(Empire.SENTINEL.get(), new BlockPos(8, 1, 4));
            guard.setNoAi(true);
            guard.skipIntro();
            guard.setMinorBoss(true);
            List<String> said = new ArrayList<>();
            Vec3 nearGuard = guard.position();
            h.getLevel().getServer().getCommands().performPrefixedCommand(source(h, nearGuard, said, 4), "celestialascent boss info");
            h.assertTrue(said.get(0).contains("frost_titan"), "the main boss, though the guard is nearer: " + said);
            boss.discard();
            said.clear();
            h.getLevel().getServer().getCommands().performPrefixedCommand(source(h, nearGuard, said, 4), "celestialascent boss info");
            h.assertTrue(said.get(0).contains("sentinel_construct") && said.contains("minor boss: no safety net, no gear scaling"),
                    "alone, the guard is described as minor: " + said);
        } finally {
            boss.discard();
            if (guard != null) guard.discard();
        }
        h.succeed();
    }
}

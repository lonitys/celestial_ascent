package com.celestialascent.datagen;

import java.util.function.BiConsumer;

/**
 * The builds' texts (perks, sockets, the station's tabs, the coin shortfall), English and German side by side in one file:
 * LangGen.addTranslations calls {@link #en}, LangGenDe's table {@link #de}. German numbers in the German style (a decimal
 * comma, a space before %, a thousands dot); a percent sign is written %%; a line shown in a tooltip ends without a period.
 */
final class BuildLang {
    private BuildLang() {}

    static void en(BiConsumer<String, String> add) {
        coinsEn(add);
    }

    static void de(BiConsumer<String, String> de) {
        coinsDe(de);
    }

    // ---- coins (the price and the shortfall come formatted for their reader)

    private static void coinsEn(BiConsumer<String, String> add) {
        add.accept("message.celestialascent.coins_short", "Costs %s: you are %s short. Your carried coins or your bank balance must cover it on its own.");
    }

    private static void coinsDe(BiConsumer<String, String> de) {
        de.accept("message.celestialascent.coins_short", "Kostet %s: dir fehlen %s. Deine mitgeführten Münzen oder dein Bankguthaben müssen es allein decken.");
    }
}

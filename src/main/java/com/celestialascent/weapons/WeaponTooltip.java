package com.celestialascent.weapons;

import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.build.BuildTooltip;
import com.celestialascent.titans.Element;
import com.celestialascent.weapons.ranged.RangedAbilities;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.ShotDamage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Tooltip of a weapon or tool: element, a bow's or crossbow's shot (it has no attack damage), abilities at its stage, the
 * bosses it counters, evolution, perks and sockets. From stage II on two pages (evolution.build.BuildTooltip): the element,
 * the shot, the evolution and the build; with Shift held the abilities and the bosses.
 */
public final class WeaponTooltip {
    private WeaponTooltip() {}

    private static final String K = "tooltip.celestialascent.";

    /**
     * A value in the reader's language, to two decimals: a whole number as it is ("4"), else its decimals with the
     * reader's decimal mark ("1.5", "4.25"; German "1,5", "4,25"): message.celestialascent.decimal (the whole and the
     * tenth) or message.celestialascent.decimal2 (the whole, the tenth and the hundredth), each an int, as
     * boss.difficulty.ScalingNotice#decimal does. Not negative.
     */
    static Object num(double v) {
        long hundredths = Math.round(Math.max(0, v) * 100);
        if (hundredths % 100 == 0) return String.valueOf(hundredths / 100);
        if (hundredths % 10 == 0) return Component.translatable("message.celestialascent.decimal", (int) (hundredths / 100), (int) (hundredths / 10 % 10));
        return Component.translatable("message.celestialascent.decimal2", (int) (hundredths / 100), (int) (hundredths / 10 % 10), (int) (hundredths % 10));
    }

    static String pct(float v) {
        return String.valueOf(Math.round(v * 100));
    }

    public static void append(ItemStack s, List<Component> lines, TooltipFlag flag) {
        CelestialWeapon w = CelestialWeapon.of(s);
        if (w == null) return;
        boolean paged = BuildTooltip.paged(s), shift = paged && flag.hasShiftDown();
        if (!shift && CelestialWeapon.infusable(s)) {
            Element e = CelestialWeapon.element(s);
            lines.add(e == null ? Component.translatable(K + "no_element").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.translatable(K + "element", Component.translatable("element.celestialascent." + e.key)).withColor(e.color));
        }
        if (!shift && w.kind().ranged()) {
            int ticks = w.kind() == WeaponKind.BOW ? RangedValues.drawTicks(null) : RangedValues.loadTicks(s, null);
            lines.add(line("shot." + w.kind().key, num(ShotDamage.plain(s)), num(ticks / 20.0)).withStyle(ChatFormatting.DARK_GREEN)); // as vanilla's attack damage
        }
        if (!paged || shift) abilities(s, w, lines);
        if (shift) return;
        ArmorStages.tooltip(s, lines, paged);
        BuildTooltip.append(s, lines); // C2: its perks and sockets, after the stage's lines
        if (!paged) return;
        List<Component> behind = new ArrayList<>();
        abilities(s, w, behind);
        if (!behind.isEmpty()) lines.add(BuildTooltip.hint(s)); // a titan sword or battleaxe without an element has nothing to show there
    }

    /** What the weapon does: its abilities at its stage, the bosses it is strong against and those that resist it. */
    private static void abilities(ItemStack s, CelestialWeapon w, List<Component> lines) {
        int st = WeaponAbilities.stage(s);
        boolean ranged = w.kind().ranged();
        Set<WeaponAbilities.Ability> abilities = WeaponAbilities.abilities(s);
        if (w.kind() == WeaponKind.MULTITOOL) {
            lines.add(line("ability.multitool"));
            if (st >= 2) lines.add(line("ability.multitool_speed", st - 1));
        }
        for (WeaponAbilities.Ability a : abilities) {
            lines.add(switch (a) {
                case FROST -> line("ability.frost", num(WeaponAbilities.frostTicks(st) / 20.0));
                case TIDE -> line("ability.tide", num(WeaponAbilities.tideKnockback(st)), num(WeaponAbilities.TIDE_WET_BONUS));
                case STORM -> line("ability.storm", pct(WeaponAbilities.STORM_CHANCE), WeaponAbilities.stormTargets(st), pct(WeaponAbilities.stormShare(st)));
                case MAGMA -> line("ability.magma", WeaponAbilities.magmaSeconds(st));
                case ENDER_STRIKE -> line(ranged ? "ability.ender_arrow" : "ability.ender_strike",
                        ranged ? RangedAbilities.enderRange(st) : WeaponAbilities.enderRange(st), num(WeaponAbilities.enderCooldown(st) / 20.0));
                case FALLING_STAR -> line((ranged ? "ability.falling_star_shot" : "ability.falling_star") + (w.set() == SetId.ASCENDANT ? "_any" : ""),
                        num(WeaponAbilities.starDamage(st)), WeaponAbilities.STAR_COOLDOWN / 20);
                case VOID -> line("ability.void", pct(WeaponAbilities.voidPierce(st)), ranged ? num(RangedAbilities.voidHeal(st) * 100) : pct(WeaponAbilities.voidHeal(st)));
                case AREA_MINING -> line("ability.area_mining", Component.translatable(K + (s.getOrDefault(Weapons.AREA_MINING.get(), false) ? "on" : "off"))
                        .withStyle(s.getOrDefault(Weapons.AREA_MINING.get(), false) ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
                case ORE_SENSE -> line("ability.ore_sense", WeaponAbilities.oreRadius(st), WeaponAbilities.ORE_GLOW_TICKS / 20);
                case DIRECT_DROPS -> line("ability.direct_drops");
            });
        }
        if (w.set() == SetId.ASCENDANT) {
            lines.add(Component.translatable(K + "strong_all", pct(BossCounters.ASCENDANT_BONUS - 1)).withStyle(ChatFormatting.GREEN));
        } else {
            List<String> strong = BossCounters.strongAgainst(s);
            if (!strong.isEmpty()) lines.add(Component.translatable(K + "strong_against", bosses(strong)).withStyle(ChatFormatting.GREEN));
            List<String> resisted = BossCounters.resistedBy(s);
            if (!resisted.isEmpty()) lines.add(Component.translatable(K + "resisted_by", bosses(resisted)).withStyle(ChatFormatting.RED));
        }
    }

    private static MutableComponent line(String key, Object... args) {
        return Component.literal(" ").append(Component.translatable(K + key, args)).withStyle(ChatFormatting.GRAY);
    }

    /** "Magma Titan, Sentinel Construct" in the player's language. */
    static Component bosses(List<String> paths) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < paths.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(Component.translatable("entity.celestialascent." + paths.get(i)));
        }
        return out;
    }
}

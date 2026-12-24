package com.celestialascent.economy;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Coin value math and inventory payment helpers. */
public final class Coins {
    private Coins() {}

    /** Value of one item of this stack (0 if not a coin). */
    public static long unitValue(ItemStack stack) {
        return stack.getItem() instanceof CoinItem c ? c.tier.value : 0;
    }

    /** Total value of this stack. */
    public static long valueOf(ItemStack stack) {
        return unitValue(stack) * stack.getCount();
    }

    /** Splits an amount into the fewest coin stacks (greedy, largest tier first). */
    public static List<ItemStack> breakdown(long amount) {
        List<ItemStack> out = new ArrayList<>();
        CoinTier[] tiers = CoinTier.values();
        for (int i = tiers.length - 1; i >= 0 && amount > 0; i--) {
            long n = amount / tiers[i].value;
            amount -= n * tiers[i].value;
            while (n > 0) {
                int c = (int) Math.min(n, 64);
                out.add(new ItemStack(Economy.coin(tiers[i]), c));
                n -= c;
            }
        }
        return out;
    }

    /** Value of all coins in the player's inventory. */
    public static long countInventory(Player p) {
        long total = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) total += valueOf(inv.getItem(i));
        return total;
    }

    /** Removes every coin from the inventory and returns their total value. */
    public static long takeAll(Player p) {
        long total = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            long v = valueOf(s);
            if (v > 0) {
                total += v;
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        return total;
    }

    /** Gives coins worth {@code amount}; anything that does not fit is dropped at the player's feet. */
    public static void give(Player p, long amount) {
        for (ItemStack s : breakdown(amount)) {
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
    }

    /** Removes coins worth exactly {@code amount} from the inventory (making change). False if not enough. */
    public static boolean removeFromInventory(Player p, long amount) {
        if (amount <= 0) return true;
        if (countInventory(p) < amount) return false;
        long total = takeAll(p);
        give(p, total - amount);
        return true;
    }

    /** Pays with carried coins first, then the bank balance. False (and nothing taken) if short. */
    public static boolean pay(Player p, long amount) {
        if (amount <= 0) return true;
        if (countInventory(p) >= amount) return removeFromInventory(p, amount);
        if (p instanceof ServerPlayer sp) {
            Bank bank = Bank.get(sp.server);
            if (bank.balance(sp.getUUID()) >= amount) return bank.withdraw(sp.getUUID(), amount);
        }
        return false;
    }

    /**
     * The language the local side reads in: the client's selected language once client.ClientSetup sets it, "en_us" on a
     * dedicated server.
     */
    public static volatile Supplier<String> localLanguage = () -> "en_us";

    /** An amount for the local reader, e.g. "1,250 ✦" (German "1.250 ✦"): the client's own screens and tooltips. */
    public static String format(long amount) {
        return format(amount, localLanguage.get());
    }

    /** An amount for a player the server writes to, in the language that player's client reported. */
    public static String format(long amount, ServerPlayer reader) {
        return format(amount, reader.getLanguage());
    }

    /**
     * An amount in a language, never in the machine's locale (decision I.1: a Swiss system showed 15'900): the thousands
     * grouped with '.' for a language code starting with "de", ',' for every other, then " ✦". A negative amount keeps
     * its one '-' before the groups (the digits are Long.toString's without its sign, so Long.MIN_VALUE reads right too).
     */
    public static String format(long amount, String language) {
        char group = language != null && language.startsWith("de") ? '.' : ',';
        String digits = Long.toString(amount);
        if (amount < 0) digits = digits.substring(1);
        StringBuilder out = new StringBuilder(amount < 0 ? "-" : "");
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) out.append(group);
            out.append(digits.charAt(i));
        }
        return out.append(" ✦").toString();
    }

    /** A player's bank balance (a ServerPlayer's), else 0. */
    public static long bank(Player p) {
        return p instanceof ServerPlayer sp ? Bank.get(sp.server).balance(sp.getUUID()) : 0;
    }

    /**
     * Whether {@link #charge} pays {@code amount}: for a creative player always, else when the carried coins alone or the
     * bank balance alone cover it, as {@link #pay} takes from one of them.
     */
    public static boolean canPay(Player p, long amount) {
        return amount <= 0 || p.getAbilities().instabuild || countInventory(p) >= amount || bank(p) >= amount;
    }

    /** What the player lacks for {@code amount}: 0 when it can pay, else the amount less the larger of carried and bank. */
    public static long shortfall(Player p, long amount) {
        return canPay(p, amount) ? 0 : amount - Math.max(countInventory(p), bank(p));
    }

    /** Pays {@code amount} as {@link #pay} does; a creative player pays nothing (as at the pylon). */
    public static boolean charge(Player p, long amount) {
        return p.getAbilities().instabuild || pay(p, amount);
    }

    /** The refusal of a cost the player cannot pay (decision I.2): the price and the shortfall, and that one source must cover it. */
    public static Component shortfallMessage(ServerPlayer p, long amount) {
        return Component.translatable("message.celestialascent.coins_short", format(amount, p), format(shortfall(p, amount), p))
                .withStyle(ChatFormatting.RED);
    }
}

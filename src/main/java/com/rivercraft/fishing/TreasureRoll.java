package com.rivercraft.fishing;

/** Free bonus treasure. No currency, key, purchase or wager is involved. */
public final class TreasureRoll {
    public static final int CHEST_DENOMINATOR = 100;
    public static final int CHEST_WINNING_VALUES = 25;
    public static final int PORTRAIT_DENOMINATOR = 320;
    public static final int PORTRAIT_COUNT = 15;
    private TreasureRoll() {}
    public static boolean chest(int roll) { return roll >= 0 && roll < CHEST_WINNING_VALUES; }
    // Fifteen random portraits: each 1/320. P16 is campaign-only; roll 15 is a scroll.
    public static int portrait(int roll) { return roll >= 0 && roll < PORTRAIT_COUNT ? roll : -1; }
}

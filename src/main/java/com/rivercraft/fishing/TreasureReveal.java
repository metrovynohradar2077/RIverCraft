package com.rivercraft.fishing;

/** Cosmetic horizontal movement of the reward already granted by the server. */
public final class TreasureReveal {
    public static final long DURATION_NS = 2_800_000_000L;
    public static final long GOLD_DURATION_NS = 4_200_000_000L;
    public static final int LEFT=16, RIGHT=294, END=123, SIZE=64, PITCH=76;
    public static final int START=RIGHT+4*PITCH;
    private TreasureReveal() {}
    public static long duration(boolean gold) { return gold ? GOLD_DURATION_NS : DURATION_NS; }
    public static boolean finished(long elapsedNs, boolean gold) { return elapsedNs >= duration(gold); }
    public static boolean canClose(long elapsedNs, boolean gold) { return !gold || finished(elapsedNs,true); }
    public static double progress(long elapsedNs, boolean gold) {
        double t = Math.max(0.0, Math.min(1.0, elapsedNs / (double) duration(gold)));
        double remaining=1-t;
        return 1-remaining*remaining*remaining;
    }
    public static double cardLeftExact(long elapsedNs, boolean gold) { return END+(START-END)*(1-progress(elapsedNs,gold)); }
    public static int cardLeft(long elapsedNs, boolean gold) { return (int)Math.round(cardLeftExact(elapsedNs,gold)); }
    public static int visibleWidth(long elapsedNs, boolean gold) { return Math.max(0,Math.min(SIZE,RIGHT-cardLeft(elapsedNs,gold))); }
    public static int firstCard(double x) { return (int)Math.floor((LEFT-x-SIZE)/PITCH); }
    public static int lastCard(double x) { return (int)Math.ceil((RIGHT-x)/PITCH); }
    public static int cropStart(double x) { return Math.max(0,Math.min(128,(int)Math.ceil((LEFT-x)*2))); }
    public static int cropEnd(double x) { return Math.max(0,Math.min(128,(int)Math.floor((RIGHT-x)*2))); }
}

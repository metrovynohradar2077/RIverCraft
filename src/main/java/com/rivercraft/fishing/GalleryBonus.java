package com.rivercraft.fishing;
/** Work units are half-percent ticks (200 = one normal tick). */
public final class GalleryBonus {
    public static final int RADIUS=5, PORTRAIT_COUNT=16, WORK_PER_PORTRAIT=5;
    public static final double PER_PORTRAIT=2.5;
    private GalleryBonus() {}
    public static int add(int mask,int index) { return index>=0&&index<PORTRAIT_COUNT?mask|(1<<index):mask; }
    public static int count(int mask) { return Integer.bitCount(mask & ((1<<PORTRAIT_COUNT)-1)); }
    public static double percent(int mask) { return count(mask)*PER_PORTRAIT; }
    public static String displayPercent(int mask) { int half=count(mask)*5; return (half/2)+(half%2==0?"":".5"); }
    public static int workPerTick(int mask) { return 200+count(mask)*WORK_PER_PORTRAIT; }
    public static boolean inRange(double dx,double dy,double dz) { return dx*dx+dy*dy+dz*dz<=RADIUS*RADIUS; }
}

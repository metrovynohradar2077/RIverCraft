package com.rivercraft.fishing;
/** Server-side bounded vanilla enchantment modifiers. */
public final class FishingBalance {
    private FishingBalance() {}
    public static int level(int value) { return Math.max(0, Math.min(3, value)); }
    public static int waitWork(int galleryMask, int lure) { return GalleryBonus.workPerTick(galleryMask) + 24 * level(lure); }
    public static double rareWeight(double base, int luck) { return base * (1 + .20 * level(luck)); }
    public static boolean treasureAllowed(boolean lava, boolean water) { return !lava && water; }
}

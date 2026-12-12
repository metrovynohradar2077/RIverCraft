package com.rivercraft.fishing;
/** Pure rules shared by the server and regression tests. */
public final class AbyssBalance {
    public static final double BOSS_CHANCE = .05;
    private AbyssBalance() {}
    public static boolean bossRoll(double roll) { return roll >= 0 && roll < BOSS_CHANCE; }
    public static boolean habitat(boolean lava, boolean abyss, String habitat) {
        return lava == habitat.startsWith("lava") && abyss == habitat.startsWith("void");
    }
    public static boolean treasure(boolean lava, boolean abyss, boolean water) { return !lava && !abyss && water; }
}

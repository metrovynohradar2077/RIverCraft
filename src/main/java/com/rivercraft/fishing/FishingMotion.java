package com.rivercraft.fishing;

/** Tick-based physics and bounded frame interpolation, independent of Minecraft. */
final class FishingMotion {
    private FishingMotion() {}
    static double clamp(double v, double min, double max) { return Math.max(min, Math.min(max, v)); }
    static double ease(double current, double goal, double response) { return current + (goal-current)*response; }
    record Move(double position, double velocity) {}
    static Move fish(double position, double velocity, double goal, double speed) {
        double desired = clamp((goal-position)*.19, -speed, speed);
        return step(position, ease(velocity, desired, .24));
    }
    static Move cursor(double position, double velocity, boolean reeling) {
        double desired = reeling ? Math.min(.033, (.95-position)*.30) : -Math.min(.028, (position-.05)*.30);
        return step(position, ease(velocity, desired, .23));
    }
    private static Move step(double position, double velocity) {
        double next = clamp(position+velocity,.05,.95);
        return new Move(next, next <= .05 || next >= .95 ? 0 : velocity);
    }
    static float blend(float from, float to, double fraction) {
        return (float)ease(from,to,clamp(fraction,0,1));
    }
    static long frameInterval(long previous, long elapsed) {
        // Smooth arrival jitter without extrapolating beyond a server snapshot.
        return (long)ease(previous,clamp(elapsed, 35_000_000L, 100_000_000L),.25);
    }
}

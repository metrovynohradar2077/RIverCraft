package com.rivercraft.fishing;
/** Old tile indices 0..6 are preserved for existing worlds. */
public final class PortraitLayout {
    public static final int MAX_PART=31;
    private PortraitLayout() {}
    public static int first(int part) { return part==0?0:part<=2?1:part<=6?3:part<=15?7:16; }
    public static int last(int part) { return part==0?0:part<=2?2:part<=6?6:part<=15?15:31; }
    public static int width(int part) { return part<=2?1:part<=6?2:part<=15?3:4; }
    public static int height(int part) { return part==0?1:part<=2?2:width(part); }
    public static int dx(int part) { return (part-first(part))%width(part); }
    public static int dy(int part) { return (part-first(part))/width(part); }
    public static int next(int part) { return part==0?1:part<=2?3:part<=6?7:part<=15?16:0; }
}

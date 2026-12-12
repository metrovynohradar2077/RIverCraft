package com.rivercraft.fishing;

/** Server tick timing for a single, non-repeatable reaction check. */
final class SkillCheck {
    static final int NONE=0, HIT=1, MISS=2, LATE_GRACE=2;
    static final int MAX_PER_FIGHT=3;
    private SkillCheck() {}
    static boolean eligible(double strength,double weight) { return strength+weight/18.0>=1.50 || weight>=8; }
    record Window(int duration,int start,int width) {
        boolean hit(long age) { return age>=start && age<=start+width+LATE_GRACE && age<duration; }
        boolean expired(long age) { return age>=duration; }
    }
    static Window window(double difficulty,int roll) {
        int duration=difficulty>=2.0?30:36;
        int width=difficulty>=2.0?5:7;
        int start=8+Math.floorMod(roll,duration-width-8-4);
        return new Window(duration,start,width);
    }
    static double progress(double current,boolean hit) { return Math.max(Math.min(current,.04),Math.min(1,current+(hit?.10:-.10))); }
    static double stamina(double current,boolean hit) { return Math.max(0,Math.min(100,current+(hit?-9:5))); }
    static double distance(double current,boolean hit) { return Math.max(.6,current+(hit?-.8:.8)); }
}

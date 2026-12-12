package com.rivercraft.fishing;
public final class RelicBalance {
    private RelicBalance() {}
    public static int speed(int relic,boolean full) { return (relic==1?15:0)+(full?8:0); }
    public static double rare(double weight,int relic) { return relic==3?weight*1.20:weight; }
    public static int wear(int amount,int relic,double roll) {
        if(relic!=2||amount<=0) return amount;
        double exact=amount*.75; int floor=(int)exact;
        return floor+(roll<exact-floor?1:0);
    }
}

package com.rivercraft.fishing;
public final class SkillCheckTest {
    private static void require(boolean ok) { if(!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        int windows=0, ages=0;
        for(double difficulty:new double[]{.8,1.5,1.99,2,2.5}) for(int roll=-1000;roll<=1000;roll++) {
            var w=SkillCheck.window(difficulty,roll); windows++;
            require(w.start()>=8 && w.start()+w.width()+SkillCheck.LATE_GRACE<w.duration());
            require(!w.hit(w.start()-1) && w.hit(w.start()) && w.hit(w.start()+w.width()));
            require(!w.hit(w.duration()) && w.expired(w.duration()));
            for(int age=-1;age<=w.duration()+1;age++) {
                require(w.hit(age)==(age>=w.start() && age<=w.start()+w.width()+2 && age<w.duration())); ages++;
            }
        }
        require(!SkillCheck.eligible(.8,1.4)); require(SkillCheck.eligible(1.8,.1)); require(SkillCheck.eligible(1.1,8));
        for(int i=0;i<=1000;i++) {
            double p=i/1000.0;
            require(SkillCheck.progress(p,true)>=p && SkillCheck.progress(p,false)<=p);
            require(SkillCheck.progress(p,true)<=1 && SkillCheck.progress(p,false)>=0);
            require(SkillCheck.stamina(i/10.0,true)>=0 && SkillCheck.stamina(i/10.0,false)<=100);
            require(SkillCheck.distance(.6+p,true)>=.6);
        }
        require(SkillCheck.MAX_PER_FIGHT==3);
        System.out.println("Skill checks: "+windows+" windows, "+ages+" timing cases; bounds OK");
    }
}

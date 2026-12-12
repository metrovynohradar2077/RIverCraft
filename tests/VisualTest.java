package com.rivercraft.fishing;
import java.util.Random;
public class VisualTest {
    public static void main(String[] args) {
        var rng=new Random(32); var v=new FishingVisual(); long now=1_000_000_000L;
        double f=.5,c=.5,fv=0,cv=0,goal=.5; boolean held=false;
        double totalOld=0,totalNew=0; int n=0;
        for(int i=0;i<100000;i++) {
            if(i%30==0) goal=.05+rng.nextDouble()*.9;
            if(i%19==0) held=!held;
            var fm=FishingMotion.fish(f,fv,goal,.025); f=fm.position();fv=fm.velocity();
            var cm=FishingMotion.cursor(c,cv,held);c=cm.position();cv=cm.velocity();
            now+=35_000_000L+rng.nextInt(30_000_001);
            v.accept((float)f,(float)c,(float)fv,(float)cv,now,held);
            for(int k=0;k<5;k++) {
                var sample=v.sample(now+k*12_500_000L,held);
                if(!Float.isFinite(sample.fish())||!Float.isFinite(sample.cursor())||sample.fish()<.05f||sample.fish()>.95f||sample.cursor()<.05f||sample.cursor()>.95f) throw new AssertionError("out of range");
            }
            var stale=v.sample(now+3_000_000_000L,held);
            if(Math.abs(stale.fish()-f)>.026 || Math.abs(stale.cursor()-c)>.034)throw new AssertionError("unbounded extrapolation");
            if(i%1000==0){v.reset();v.accept((float)f,(float)c,(float)fv,(float)cv,now,held);var exact=v.sample(now,held);if(Math.abs(exact.fish()-f)>1e-6||Math.abs(exact.cursor()-c)>1e-6)throw new AssertionError("reset");}
        }
        v.reset();v.accept(.5f,.5f,0,0,now,false);
        if(v.sample(now+50_000_000L,true).cursor()<=.5f||v.sample(now+50_000_000L,false).cursor()>=.5f)throw new AssertionError("input prediction");
        System.out.println("100,000 snapshots / 500,000 visual samples: bounded, finite; stale prediction, reset and local input OK");
    }
}

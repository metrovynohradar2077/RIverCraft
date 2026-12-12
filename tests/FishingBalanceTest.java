import com.rivercraft.fishing.FishingBalance;
public class FishingBalanceTest {
    public static void main(String[] args) {
        for(int mask=0;mask<65536;mask++) for(int level=-1;level<=5;level++) {
            int work=FishingBalance.waitWork(mask,level);
            if(work<200||work>352) throw new AssertionError(work);
            if(Math.abs(FishingBalance.rareWeight(2,level)-2*(1+.2*Math.max(0,Math.min(3,level))))>1e-9) throw new AssertionError();
        }
        if(FishingBalance.waitWork(65535,3)!=352 || FishingBalance.treasureAllowed(true,true) || FishingBalance.treasureAllowed(false,false) || !FishingBalance.treasureAllowed(false,true)) throw new AssertionError();
        System.out.println("458752 balance cases + fluid checks passed");
    }
}

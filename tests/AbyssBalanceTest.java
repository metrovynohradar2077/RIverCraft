import com.rivercraft.fishing.AbyssBalance;
public final class AbyssBalanceTest {
    public static void main(String[] args) {
        int hits=0;
        for(int i=0;i<100000;i++) if(AbyssBalance.bossRoll((i+.5)/100000.0)) hits++;
        if(hits!=5000 || AbyssBalance.bossRoll(.05)) throw new AssertionError("boss chance");
        String[] habitats={"fresh","river","abyss","lava","lava_rare","void","void_rare","void_legend"};
        for(String h:habitats) {
            int count=0;
            for(int m=0;m<3;m++) if(AbyssBalance.habitat(m==1,m==2,h)) count++;
            if(count!=1) throw new AssertionError(h);
        }
        for(int m=0;m<3;m++) for(boolean water:new boolean[]{false,true})
            if(AbyssBalance.treasure(m==1,m==2,water)!=(m==0&&water)) throw new AssertionError("treasure medium");
        System.out.println("100000 boss-roll samples; habitat exclusivity and water-only treasure OK");
    }
}

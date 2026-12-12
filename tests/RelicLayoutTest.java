import com.rivercraft.fishing.*;
import java.util.HashSet;
public final class RelicLayoutTest {
 public static void main(String[] args) {
  for(int mask=0;mask<65536;mask++) for(int lure=0;lure<=3;lure++) for(int relic=0;relic<=3;relic++) for(boolean full:new boolean[]{false,true}) {
   int work=FishingBalance.waitWork(mask,lure)+2*RelicBalance.speed(relic,full);
   if(work<200||work>398)throw new AssertionError(work);
  }
  for(int amount=1;amount<=100;amount++) {
   long sum=0;for(int i=0;i<1000;i++)sum+=RelicBalance.wear(amount,2,(i+.5)/1000.0);
   if(sum!=amount*750L)throw new AssertionError("wear "+amount);
  }
  for(int part=0;part<32;part++) {
   int first=PortraitLayout.first(part),last=PortraitLayout.last(part);
   var positions=new HashSet<String>();
   for(int i=first;i<=last;i++) if(!positions.add(PortraitLayout.dx(i)+":"+PortraitLayout.dy(i)))throw new AssertionError("overlap");
   if(positions.size()!=(PortraitLayout.width(part)*PortraitLayout.height(part)))throw new AssertionError("size");
   int n=part;for(int i=0;i<5;i++)n=PortraitLayout.next(n);
   if(n!=first)throw new AssertionError("cycle");
  }
  if(RelicBalance.rare(10,3)!=12||RelicBalance.rare(10,1)!=10)throw new AssertionError("rare");
  System.out.println("2097152 relic/gear combinations, 100000 wear rolls, 32 portrait tile indices passed");
 }
}

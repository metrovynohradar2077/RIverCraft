package com.rivercraft.fishing;
public final class GalleryBonusTest {
 public static void main(String[] args){
  for(int mask=0;mask<65536;mask++) {
   int count=Integer.bitCount(mask);
   if(GalleryBonus.count(mask)!=count||GalleryBonus.percent(mask)!=2.5*count||GalleryBonus.workPerTick(mask)!=200+5*count)throw new AssertionError("count");
   for(int i=0;i<16;i++) {
    int once=GalleryBonus.add(mask,i);
    if(GalleryBonus.add(once,i)!=once)throw new AssertionError("duplicate");
   }
   int work=56000,ticks=0;
   while(work>0){work-=GalleryBonus.workPerTick(mask);ticks++;}
   if(ticks!=(int)Math.ceil(56000.0/(200+5*count)))throw new AssertionError("speed");
  }
  if(!GalleryBonus.inRange(3,4,0)||!GalleryBonus.inRange(0,0,5)||GalleryBonus.inRange(5,1,0)||GalleryBonus.inRange(4,4,0)||GalleryBonus.inRange(5.001,0,0))throw new AssertionError("range");
  int work=56000;
  for(int i=0;i<100;i++)work-=GalleryBonus.workPerTick(65535);
  for(int i=0;i<140;i++)work-=GalleryBonus.workPerTick(0);
  if(work!=0)throw new AssertionError("dynamic rate");
  System.out.println("65536 gallery masks, duplicate handling, range and dynamic wait speed passed.");
 }
}

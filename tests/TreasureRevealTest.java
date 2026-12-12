package com.rivercraft.fishing;
public final class TreasureRevealTest {
 public static void main(String[] args){
  int n=0;
  for(boolean gold:new boolean[]{false,true}) {
   long duration=TreasureReveal.duration(gold);
   if(TreasureReveal.cardLeft(-1,gold)!=TreasureReveal.START || TreasureReveal.visibleWidth(0,gold)!=0 || TreasureReveal.cardLeft(duration,gold)!=123 || TreasureReveal.visibleWidth(Long.MAX_VALUE,gold)!=64)throw new AssertionError("endpoints");
   if(TreasureReveal.canClose(0,gold)==gold || !TreasureReveal.canClose(duration,gold) || TreasureReveal.finished(duration-1,gold))throw new AssertionError("close rules");
   double prev=TreasureReveal.START;
   for(long t=0;t<=duration;t+=10000){
    double x=TreasureReveal.cardLeftExact(t,gold);int w=TreasureReveal.visibleWidth(t,gold);
    if(!Double.isFinite(x)||x>prev||x<123||x>TreasureReveal.START||w<0||w>64||(w>0&&TreasureReveal.cardLeft(t,gold)+w>294))throw new AssertionError("motion");
    for(int i=TreasureReveal.firstCard(x);i<=TreasureReveal.lastCard(x);i++) {
     double card=x+i*TreasureReveal.PITCH;
     int a=TreasureReveal.cropStart(card),b=TreasureReveal.cropEnd(card);
     if(a<0||a>128||b<0||b>128)throw new AssertionError("crop bounds");
     if(b>a&&(card+a*.5<TreasureReveal.LEFT-1e-8||card+b*.5>TreasureReveal.RIGHT+1e-8))throw new AssertionError("clip");
    }
    prev=x;n++;
   }
  }
  if(TreasureReveal.duration(true)<=TreasureReveal.duration(false))throw new AssertionError("gold duration");
  System.out.println(n+" reveal samples: monotonic, clipped, correct endpoints and close rules.");
 }
}

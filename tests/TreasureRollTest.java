package com.rivercraft.fishing;
public final class TreasureRollTest {
 public static void main(String[] args){
  int chest=0;for(int i=0;i<TreasureRoll.CHEST_DENOMINATOR;i++)if(TreasureRoll.chest(i))chest++;
  int[] outcomes=new int[TreasureRoll.PORTRAIT_COUNT+1];for(int i=0;i<TreasureRoll.PORTRAIT_DENOMINATOR;i++)outcomes[TreasureRoll.portrait(i)+1]++;
  if(chest!=25||outcomes[0]!=305)throw new AssertionError();
  for(int i=1;i<outcomes.length;i++)if(outcomes[i]!=1)throw new AssertionError();
  if(TreasureRoll.chest(-1)||TreasureRoll.chest(100)||TreasureRoll.portrait(-1)!=-1||TreasureRoll.portrait(15)!=-1||TreasureRoll.portrait(320)!=-1)throw new AssertionError();
  System.out.println("25/100 chest; 15/320 portraits; 305/320 writ; 1/320 each.");
 }
}

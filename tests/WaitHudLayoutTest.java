import com.rivercraft.fishing.*;
public final class WaitHudLayoutTest {
 public static void main(String[] args) {
  int font=9;
  if(WaitHudLayout.TITLE+font>=WaitHudLayout.DIVIDER || WaitHudLayout.HINT<=WaitHudLayout.DIVIDER || WaitHudLayout.HINT+font>=WaitHudLayout.BONUS || WaitHudLayout.BONUS+font>=WaitHudLayout.BOTTOM_BORDER || WaitHudLayout.BAR_BOTTOM>=WaitHudLayout.BONUS) throw new AssertionError("HUD overlap");
  for(int mask=0;mask<65536;mask++) if(Double.parseDouble(GalleryBonus.displayPercent(mask))!=GalleryBonus.percent(mask)) throw new AssertionError("display mismatch");
  if(!GalleryBonus.displayPercent(255).equals("20")||!GalleryBonus.displayPercent(65535).equals("40")||!GalleryBonus.displayPercent(1).equals("2.5")) throw new AssertionError("format");
  System.out.println("HUD row separation and all 65536 displayed bonus masks passed");
 }
}

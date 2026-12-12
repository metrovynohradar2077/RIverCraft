package com.rivercraft.fishing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class ShipTheme {
    static final int INK=0xffecdec6, MUTED=0xffb7b9c7, GOLD=0xffdab277, TEAL=0xff83dacc, PAPER_INK=0xff31263a;
    private static final ResourceLocation PANEL=texture("panel"), GALLEY=texture("galley"), BUTTONS=texture("buttons");
    static final ResourceLocation PARCHMENT=texture("parchment");

    private ShipTheme() {}
    private static ResourceLocation texture(String name) { return ForgottenOcean.id("textures/ship/"+name+".png"); }

    static void panel(GuiGraphics g,int x,int y,int width,int height,boolean galley) {
        g.blit(galley?GALLEY:PANEL,x,y,width,height,0,0,320,232,320,232);
    }

    static void paper(GuiGraphics g,int x,int y,int width,int height) {
        g.blit(PARCHMENT,x,y,width,height,0,0,320,232,320,232);
    }

    static void slot(GuiGraphics g,int x,int y) {
        g.fill(x-1,y-1,x+17,y+17,0xff80674c);
        g.fillGradient(x,y,x+16,y+16,0xff111824,0xff273445);
        g.fill(x,y+15,x+16,y+16,0xff46515c);
    }

    static void meter(GuiGraphics g,int x,int y,int w,int h,double fraction,int color) {
        g.fill(x,y,x+w,y+h,0xff141825);
        int fill=(int)Math.round(Math.max(0,Math.min(1,fraction))*(w-2));
        g.fillGradient(x+1,y+1,x+1+fill,y+h-1,color,0xff405169);
        g.renderOutline(x,y,w,h,0xff8a6a48);
    }

    static void fit(GuiGraphics g,net.minecraft.client.gui.Font font,Component text,int x,int y,int width,int color,boolean centered) {
        int measured=font.width(text);
        float scale=measured>width ? width/(float)measured : 1;
        g.pose().pushPose();
        g.pose().translate(centered ? x-measured*scale/2 : x,y,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,0,color,false);
        g.pose().popPose();
    }

    static final class BrassButton extends Button {
        private long pressed;
        boolean selected;
        BrassButton(int x,int y,int width,int height,Component label,OnPress action) {
            super(x,y,width,height,label,action,DEFAULT_NARRATION);
        }
        @Override public void onPress() {
            pressed=net.minecraft.Util.getMillis();
            super.onPress();
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            boolean down=net.minecraft.Util.getMillis()-pressed<130;
            int state=!active?0:down || selected?3:isHoveredOrFocused()?2:1;
            g.blit(BUTTONS,getX(),getY(),getWidth(),getHeight(),0,state*16,80,16,80,64);
            var font=Minecraft.getInstance().font;
            fit(g,font,getMessage(),getX()+getWidth()/2,getY()+(getHeight()-8)/2+(down?1:0),
                getWidth()-6,active?INK:MUTED,true);
        }
    }
}

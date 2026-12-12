package com.rivercraft.fishing;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Uses the actual server boss event, not a second client-side health counter. */
@Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class BossHud {
    private static long lastRender;
    private static int bottom;
    public static int fishingOffset() { return System.nanoTime()-lastRender<200_000_000L?bottom:0; }
    @SubscribeEvent public static void draw(CustomizeGuiOverlayEvent.BossEventProgress event) {
        var boss=event.getBossEvent();
        if(!(boss.getName().getContents() instanceof TranslatableContents text)||!text.getKey().startsWith("rivercraft.bossbar.")) return;
        var mc=Minecraft.getInstance(); var g=event.getGuiGraphics();
        int w=Math.min(282,mc.getWindow().getGuiScaledWidth()-16), h=35;
        if(w<90) return;
        int x=(mc.getWindow().getGuiScaledWidth()-w)/2,y=event.getY();
        int accent=text.getKey().endsWith("drowned_warden")?0xff65bdb2:text.getKey().endsWith("ash_warden")?0xffd97850:0xffb993e7;
        int gold=0xffb99762;
        event.setCanceled(true); event.setIncrement(h+5);
        g.fill(x+2,y+2,x+w+2,y+h+2,0x88000000);
        g.fill(x,y,x+w,y+h,0xff100d16); g.renderOutline(x,y,w,h,gold);
        g.renderOutline(x+3,y+3,w-6,h-6,0xff554135);
        for(int dx:new int[]{5,w-10}) { g.fill(x+dx,y+5,x+dx+5,y+7,gold); g.fill(x+dx+1,y+4,x+dx+4,y+8,accent); }
        Component title=boss.getName(); float scale=Math.min(1F,(w-24F)/Math.max(1,mc.font.width(title)));
        g.pose().pushPose(); g.pose().translate(x+w/2F,y+6,0); g.pose().scale(scale,scale,1);
        g.drawCenteredString(mc.font,title,0,0,0xfff3dfbd); g.pose().popPose();
        int left=x+12,right=x+w-12,top=y+19,fill=Mth.clamp(Math.round((right-left-2)*boss.getProgress()),0,right-left-2);
        g.fill(left,top,right,top+11,0xff08070c); g.renderOutline(left,top,right-left,11,0xff7b6146);
        if(fill>0) { g.fill(left+1,top+1,left+1+fill,top+10,accent); g.fill(left+1,top+1,left+1+fill,top+3,0x55ffffff); }
        for(int i=1;i<10;i++) { int xx=left+1+(right-left-2)*i/10; g.fill(xx,top+1,xx+1,top+10,0x880e0b12); }
        long now=System.nanoTime(); if(y<=12||now-lastRender>100_000_000L) bottom=0;
        bottom=Math.max(bottom,y+h+5); lastRender=now;
    }
}

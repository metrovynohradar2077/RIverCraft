package com.rivercraft.fishing;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Compact top-centre HUD. Text and meters always use the last authoritative packet. */
public final class FishingHud {
    private static final int INK=0xff100e16, EDGE=0xff8b6943, TEXT=0xfff1e6d2, MUTED=0xffb4a69a;
    private static final int GOLD=0xffe9c27f, GREEN=0xff83d7b1, BLUE=0xffb1a1e9, RED=0xfff08b83;
    private static final int WIDTH=270;
    private static final ResourceLocation FIGHT_ART=new ResourceLocation(RiverCraft.ID,"textures/gui/fight.png");
    private static final ResourceLocation WAIT_ART=new ResourceLocation(RiverCraft.ID,"textures/gui/wait.png");
    private static final ResourceLocation NOTICE_ART=new ResourceLocation(RiverCraft.ID,"textures/gui/notice.png");
    private static final FishingVisual visual=new FishingVisual();
    private static FishingNetwork.State state;
    private static long updated, stageSince;
    private static Object world, player;
    private static int bend;
    private static boolean result(int stage) { return stage==FishingNetwork.NOTICE || stage==FishingNetwork.CAUGHT; }
    private static boolean fresh(long now) {
        return state!=null && now-updated < (result(state.stage())?4_000_000_000L:1_500_000_000L);
    }
    private static void reset() { state=null; visual.reset(); bend=0; }
    public static void checkWorld(Minecraft mc) {
        if (world!=mc.level || player!=mc.player) { reset(); world=mc.level; player=mc.player; }
        if (mc.level==null || mc.player==null || !fresh(System.nanoTime())) reset();
    }
    public static boolean isFighting() {
        return fresh(System.nanoTime()) && state.stage()==FishingNetwork.FIGHT;
    }
    public static int skillId() { return isFighting()?state.skillId():0; }
    public static float rodLoad() { return isFighting()?bend*.5F:0F; }
    private static boolean reeling(Minecraft mc) {
        return mc.screen==null && mc.isWindowActive() && !mc.isPaused() && mc.options.keyUse.isDown() && !mc.options.keyShift.isDown();
    }
    public static void accept(FishingNetwork.State next) {
        Minecraft mc=Minecraft.getInstance(); checkWorld(mc);
        long now=System.nanoTime();
        if (next.stage()==FishingNetwork.CLEAR) { reset(); return; }
        if (state==null || state.stage()!=next.stage()) { visual.reset(); stageSince=now; bend=0; }
        if (next.stage()==FishingNetwork.FIGHT) {
            visual.accept(next.target(),next.cursor(),next.targetVelocity(),next.cursorVelocity(),now,reeling(mc));
            // Hysteresis keeps the three rod models from flickering at thresholds.
            if (next.tension()>=.76F) bend=2;
            else if (bend==2 && next.tension()>=.60F) bend=2;
            else if (next.tension()>=.34F || (bend>=1 && next.tension()>=.24F)) bend=1;
            else bend=0;
        }
        state=next; updated=now;
    }
    public static void render(ForgeGui gui, GuiGraphics g, float partial, int w, int h) {
        Minecraft mc=Minecraft.getInstance(); checkWorld(mc);
        long now=System.nanoTime(); var s=state;
        if (s==null || mc.player==null || mc.level==null || mc.options.hideGui || mc.screen!=null) return;
        if (!result(s.stage()) && !(mc.player.getMainHandItem().getItem() instanceof TackleRod)) return;
        if (w<100 || h<100) return;
        int height=s.stage()==FishingNetwork.FIGHT?118:result(s.stage())?49:WaitHudLayout.HEIGHT;
        float scale=Math.min(1F,Math.min((w-12F)/WIDTH,(h*.43F)/height));
        if(s.stage()==FishingNetwork.FIGHT && (s.skillId()!=0 || s.skillResult()!=0))
            scale=Math.min(scale,Math.max(.25F,(h-36F-BossHud.fishingOffset())/(height+113F)));
        g.pose().pushPose(); g.pose().translate((w-WIDTH*scale)/2F,7+BossHud.fishingOffset(),0); g.pose().scale(scale,scale,1);
        try {
            if (s.stage()==FishingNetwork.FIGHT) fight(g,mc,s,now);
            else if (result(s.stage())) notice(g,mc,s,now);
            else waiting(g,mc,s,now);
        } finally { g.pose().popPose(); }
        if(s.stage()==FishingNetwork.FIGHT && (s.skillId()!=0 || s.skillResult()!=0)) {
            float top=7+BossHud.fishingOffset()+height*scale+5;
            float available=h-29-top;
            float circleScale=Math.min(1F,Math.min((w-12F)/132F,available/108F));
            if(circleScale<=.25F) { circleScale=Math.min(.85F,(h-35F)/108F); top=(h-108*circleScale)/2F; }
            if(circleScale>0.25F) {
                g.pose().pushPose(); g.pose().translate(w/2F,top,0); g.pose().scale(circleScale,circleScale,1);
                try { skill(g,mc,s,now); } finally { g.pose().popPose(); }
            }
        }
    }
    private static void dot(GuiGraphics g,double angle,int radius,int cy,int size,int color) {
        int x=(int)Math.round(Math.sin(angle)*radius), y=cy-(int)Math.round(Math.cos(angle)*radius);
        g.fill(x-size/2,y-size/2,x-size/2+size,y-size/2+size,color);
    }
    private static void skill(GuiGraphics g,Minecraft mc,FishingNetwork.State s,long now) {
        int cy=51, radius=33;
        for(int y=-39;y<=39;y++) { int x=(int)Math.sqrt(39*39-y*y); g.fill(-x,cy+y,x+1,cy+y+1,0xe8100e16); }
        boolean active=s.skillId()!=0 && s.skillDuration()>0;
        int color=active?GOLD:s.skillResult()==SkillCheck.HIT?GREEN:RED;
        for(int i=0;i<180;i++) {
            double angle=i*Math.PI/90; double fraction=i/180.0;
            dot(g,angle,38,cy,2,EDGE);
            boolean zone=active && fraction>=s.skillStart()/(double)s.skillDuration() && fraction<=(s.skillStart()+s.skillWidth())/(double)s.skillDuration();
            dot(g,angle,radius,cy,5,zone?GOLD:0xff514453);
            if(zone) dot(g,angle,radius+2,cy,2,0xffffe7ae);
            if(i%15==0) dot(g,angle,28,cy,2,MUTED);
        }
        if(active) {
            double age=s.skillAge()+Math.min(1.0,Math.max(0,now-updated)/50_000_000.0);
            double angle=Math.min(1,age/s.skillDuration())*Math.PI*2;
            for(int r=14;r<=36;r++) dot(g,angle,r,cy,2,0xfff8f2e6);
            dot(g,angle,36,cy,4,0xfff8f2e6);
            fitted(g,mc,mc.options.keyAttack.getTranslatedKeyMessage(),0,cy-4,50,TEXT,true);
        } else fitted(g,mc,Component.literal(s.skillResult()==SkillCheck.HIT?"+":"−"),0,cy-4,30,color,true);
        fitted(g,mc,Component.translatable(active?"rivercraft.skill.title":s.skillResult()==SkillCheck.HIT?"rivercraft.skill.hit":"rivercraft.skill.miss"),0,1,132,color,true);
        fitted(g,mc,Component.translatable(active?"rivercraft.skill.hint":"rivercraft.skill.resume"),0,94,132,TEXT,true);
    }
    private static void frame(GuiGraphics g,int h,int accent) {
        ResourceLocation art=h==118?FIGHT_ART:h==WaitHudLayout.HEIGHT?WAIT_ART:NOTICE_ART;
        g.fill(4,5,WIDTH+3,h+3,0x66000000);
        g.blit(art,0,0,0,0,WIDTH,h,WIDTH,h);
        // Tiny jewel changes colour with the authoritative stage/load.
        g.fill(WIDTH/2-1,1,WIDTH/2+2,4,accent);
        g.fill(WIDTH/2,0,WIDTH/2+1,5,accent);
    }
    private static void fight(GuiGraphics g,Minecraft mc,FishingNetwork.State s,long now) {
        int tensionColor=s.tension()>1F?RED:s.tension()>=.76F?GOLD:GREEN;
        int accent=s.tension()>1F?RED:s.surge()?GOLD:GREEN;
        frame(g,118,accent);
        if (!s.icon().isEmpty()) g.renderItem(s.icon(),13,8);
        fitted(g,mc,s.label(),38,7,128,fishColor(s),false);
        fitted(g,mc,Component.translatable("rivercraft.hud.fight_title"),38,19,128,MUTED,false);
        String distance=String.format(Locale.ROOT,"%.1f",Math.ceil(s.distance()*10.0-0.00001)/10.0);
        right(g,mc,Component.translatable("rivercraft.hud.distance_value",distance),254,7,80,TEXT);
        right(g,mc,Component.translatable("rivercraft.hud.drag_value",s.drag()),254,19,80,GOLD);
        var pos=s.skillId()!=0?new FishingVisual.Positions(s.target(),s.cursor()):visual.sample(now,reeling(mc));
        int left=12, right=258, top=35, bottom=56;
        g.fill(left,top,right,bottom,0xff0c0b12);
        // The marker centre and zone use exactly the same normalized axis, including the edges.
        int axis=left+8, span=right-left-16;
        for (int i=0;i<=10;i++) {
            int x=axis+span*i/10;
            g.fill(x,top+2,x+1,top+(i%5==0?6:4),0xff5a4856);
            g.fill(x,bottom-(i%5==0?6:4),x+1,bottom-2,0xff5a4856);
        }
        float zl=axis+span*Mth.clamp(pos.cursor()-s.zone(),0,1);
        float zr=axis+span*Mth.clamp(pos.cursor()+s.zone(),0,1);
        smoothFill(g,zl,top+2,zr-zl,17,0xff254b40);
        smoothFill(g,zl,top+2,zr-zl,2,GREEN);
        smoothFill(g,zl,top+17,zr-zl,2,0xff4c977a);
        smoothFill(g,zl,top+4,1,13,0xffb1e4c4); smoothFill(g,zr-1,top+4,1,13,0xffb1e4c4);
        float fx=axis+span*pos.fish();
        g.pose().pushPose(); g.pose().translate(fx,top+10,0);
        int fc=s.surge()?GOLD:fishColor(s);
        // A jewel behind the actual species sprite, rather than a generic fish icon.
        g.fill(-9,-6,9,7,0xff15101b);
        g.fill(-9,-7,9,-6,fc); g.fill(-9,7,9,8,fc);
        if (!s.icon().isEmpty()) g.renderItem(s.icon(),-8,-8);
        else g.fill(-3,-3,4,4,fc);
        g.pose().popPose();
        // Three independent meters, not a misleading single "catch complete" percentage.
        meter(g,mc,12,62,76,Component.translatable("rivercraft.hud.control_meter"),s.progress(),(int)Math.floor(s.progress()*100),GREEN);
        meter(g,mc,97,62,76,Component.translatable("rivercraft.hud.tension"),s.tension(),(int)Math.floor(s.tension()*100),tensionColor);
        meter(g,mc,182,62,76,Component.translatable("rivercraft.hud.stamina"),s.stamina(),(int)Math.ceil(s.stamina()*100),BLUE);
        Component status; int color;
        if(s.skillId()!=0) { status=Component.translatable("rivercraft.skill.pause"); color=GOLD; }
        else if (s.tension()>1F) { status=Component.translatable("rivercraft.hud.overload"); color=RED; }
        else if (s.surge()) { status=Component.translatable("rivercraft.hud.surge_short"); color=GOLD; }
        else if (s.progress()>=1F && (s.distance()>1F || s.stamina()>.22F)) {
            status=Component.translatable("rivercraft.hud.keep_landing"); color=GOLD;
        } else if (s.aligned()) { status=Component.translatable("rivercraft.hud.aligned"); color=GREEN; }
        else { status=Component.translatable("rivercraft.hud.outside"); color=MUTED; }
        fitted(g,mc,status,135,88,242,color,true);
        fitted(g,mc,Component.translatable("rivercraft.hud.controls_short"),135,101,246,MUTED,true);
    }
    private static void meter(GuiGraphics g,Minecraft mc,int x,int y,int width,Component label,float value,int percent,int color) {
        Component number=Component.literal(percent+"%"); int nw=mc.font.width(number);
        fitted(g,mc,label,x,y,width-nw-4,MUTED,false);
        g.drawString(mc.font,number,x+width-nw,y,color,false);
        g.fill(x,y+12,x+width,y+18,0xff392e3b);
        smoothFill(g,x,y+12,width*Mth.clamp(value,0,1),6,color);
        smoothFill(g,x,y+12,width*Mth.clamp(value,0,1),1,0x66fff2ce);
        for(int i=1;i<4;i++) g.fill(x+width*i/4,y+12,x+width*i/4+1,y+18,0x77100e16);
    }
    private static void waiting(GuiGraphics g,Minecraft mc,FishingNetwork.State s,long now) {
        boolean bite=s.stage()==FishingNetwork.BITE;
        int accent=bite?GOLD:BLUE; frame(g,WaitHudLayout.HEIGHT,accent);
        Component title=Component.translatable(bite?"rivercraft.hud.bite":s.stage()==FishingNetwork.CAST?"rivercraft.hud.casting":"rivercraft.hud.wait");
        fitted(g,mc,title,135,WaitHudLayout.TITLE,246,bite?GOLD:TEXT,true);
        if (bite) {
            // Countdown is derived from the real remaining bite window, not a fake progress bar.
            float remaining=Mth.clamp(s.bite()-(float)Math.min(1,Math.max(0,now-updated)/50_000_000.0)/55F,0,1);
            g.fill(12,WaitHudLayout.BAR_TOP,258,WaitHudLayout.BAR_BOTTOM,0xff392e3b); smoothFill(g,12,WaitHudLayout.BAR_TOP,246*remaining,WaitHudLayout.BAR_BOTTOM-WaitHudLayout.BAR_TOP,GOLD);
            fitted(g,mc,Component.translatable("rivercraft.hud.bite_time",String.format(Locale.ROOT,"%.1f",Math.ceil(remaining*27.5)/10.0)),135,WaitHudLayout.BONUS,240,MUTED,true);
        } else {
            fitted(g,mc,Component.translatable(s.stage()==FishingNetwork.CAST?"rivercraft.hud.release":"rivercraft.hud.wait_hint"),135,WaitHudLayout.HINT,246,MUTED,true);
            // Indeterminate activity indicator: does not pretend to know when the fish will bite.
            if (s.stage()==FishingNetwork.WAIT && !s.label().getString().isEmpty()) {
                fitted(g,mc,s.label(),135,WaitHudLayout.BONUS,246,GOLD,true);
            } else {
                int active=(int)((now-stageSince)/180_000_000L%7);
                for (int i=0;i<7;i++) g.fill(109+i*8,WaitHudLayout.BONUS+2,114+i*8,WaitHudLayout.BONUS+5,i==active?BLUE:0xff514153);
            }
        }
    }
    private static void notice(GuiGraphics g,Minecraft mc,FishingNetwork.State s,long now) {
        boolean caught=s.stage()==FishingNetwork.CAUGHT; int color=caught?GREEN:GOLD;
        frame(g,49,color);
        int left=12;
        if (caught && !s.icon().isEmpty()) { g.renderItem(s.icon(),12,13); left=35; }
        fitted(g,mc,Component.translatable(caught?"rivercraft.hud.caught_title":"rivercraft.hud.notice_title"),left,7,WIDTH-left-12,color,false);
        fitted(g,mc,s.label(),left,21,WIDTH-left-12,caught?fishColor(s):TEXT,false);
        g.fill(12,36,258,39,0xff392e3b);
        smoothFill(g,12,36,246*(1F-Mth.clamp((now-updated)/4_000_000_000F,0,1)),3,color);
    }
    private static int fishColor(FishingNetwork.State s) {
        if (s.icon().is(RiverCraft.ABYSS_LANTERN.get())) return 0xffd7a4f5;
        if (s.icon().is(RiverCraft.MOONFIN.get()) || s.icon().is(RiverCraft.CRYPT_EEL.get())) return 0xffb6c9fa;
        return TEXT;
    }
    private static void right(GuiGraphics g,Minecraft mc,Component label,int x,int y,int max,int color) {
        int width=Math.min(max,mc.font.width(label)); fitted(g,mc,label,x-width,y,max,color,false);
    }
    private static void fitted(GuiGraphics g,Minecraft mc,Component label,int x,int y,int max,int color,boolean centered) {
        int width=mc.font.width(label); if (max<=0 || width==0) return;
        float scale=Math.min(1F,(float)max/width);
        g.pose().pushPose(); g.pose().translate(centered?x-width*scale/2F:x,y,0); g.pose().scale(scale,scale,1);
        g.drawString(mc.font,label,0,0,color,false); g.pose().popPose();
    }
    private static void smoothFill(GuiGraphics g,float x,float y,float width,int height,int color) {
        if (width<=0) return;
        g.pose().pushPose(); g.pose().translate(x,y,0); g.pose().scale(width,1,1);
        g.fill(0,0,1,height,color); g.pose().popPose();
    }
}

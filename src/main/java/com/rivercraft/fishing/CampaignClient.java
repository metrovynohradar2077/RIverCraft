package com.rivercraft.fishing;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.FORGE,value=Dist.CLIENT)
public final class CampaignClient {
    public static final KeyMapping JOURNAL=key("campaign_journal",GLFW.GLFW_KEY_J);
    public static final KeyMapping CANNON=key("campaign_cannon",GLFW.GLFW_KEY_C);
    public static final KeyMapping LAMP=key("campaign_lamp",GLFW.GLFW_KEY_V);
    public static final KeyMapping BELL=key("campaign_bell",GLFW.GLFW_KEY_B);
    public static final KeyMapping REPAIR=key("campaign_repair",GLFW.GLFW_KEY_R);
    public static final KeyMapping BOWL=key("campaign_bowl",GLFW.GLFW_KEY_N);
    private static int phase,cooldown;
    private static boolean victory,rescue;
    private static CampaignJournal.Snapshot journal=CampaignJournal.Snapshot.EMPTY;
    private static Component notice;
    private static int noticeTicks;
    private CampaignClient(){}
    private static KeyMapping key(String name,int code){return new KeyMapping("key.rivercraft."+name,KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,code,"key.categories.rivercraft");}
    static void accept(String q,int p,int cd,boolean l,boolean v,boolean r){phase=p;cooldown=cd;victory=v;rescue=r;}
    static void journal(CampaignJournal.Snapshot next,boolean open){
        var mc=Minecraft.getInstance();
        if(mc.player==null)return;
        boolean ocean=OceanMaterials.ocean(mc.player.level());
        if(ocean){
            var message=CampaignJournal.notice(journal,next);
            if(message!=null){notice=message;noticeTicks=100;}
        }
        journal=next;
        if(mc.screen instanceof CampaignJournalScreen screen)screen.update(next);
        else if(open && mc.screen==null)mc.setScreen(new CampaignJournalScreen(next));
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;Minecraft mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null){journal=CampaignJournal.Snapshot.EMPTY;phase=0;cooldown=0;victory=false;rescue=false;noticeTicks=0;notice=null;return;}
        if(!OceanMaterials.ocean(mc.level))noticeTicks=0;
        if(noticeTicks>0)noticeTicks--;
        if(mc.screen!=null)return;
        while(JOURNAL.consumeClick())FishingNetwork.sendCampaignAction(5);
        while(CANNON.consumeClick())FishingNetwork.sendCampaignAction(0);
        while(LAMP.consumeClick())FishingNetwork.sendCampaignAction(1);
        while(BELL.consumeClick())FishingNetwork.sendCampaignAction(2);
        while(REPAIR.consumeClick())FishingNetwork.sendCampaignAction(3);
        while(BOWL.consumeClick())FishingNetwork.sendCampaignAction(4);
    }
    static void hud(net.minecraftforge.client.gui.overlay.ForgeGui gui,GuiGraphics graphics,float partial,int width,int height){
        Minecraft mc=Minecraft.getInstance();
        if(!journal.started()||mc.player==null||mc.level==null||!OceanMaterials.ocean(mc.level)||mc.options.hideGui)return;
        boolean ridingShip=mc.player.getVehicle() instanceof FishingShip;
        int tracked=journal.tracked();
        boolean boss=phase>0&&!victory||victory&&!rescue;
        int panelH=(tracked>=0?27:0)+(ridingShip?12:0);
        int debugBottom=ShipCollisionDebug.hudBottomY(mc);
        int y=debugBottom>0?debugBottom+8:8;
        if(y+panelH+(boss?13:0)+(noticeTicks>0?23:0)>height-26)return;
        int edge=Math.min(width-8,310),textWidth=edge-22;
        if(panelH>0){
            graphics.fill(8,y-3,edge,y+panelH-2,0xb7101c23);
            graphics.fill(8,y-3,9,y+panelH-2,0xffb89259);
            if(tracked>=0){
                var count=Component.literal(journal.current()+"/"+journal.total());
                graphics.drawString(mc.font,mc.font.plainSubstrByWidth(CampaignJournal.quest(tracked,"title").getString(),textWidth-32),13,y,0xe9d5a0,false);
                graphics.drawString(mc.font,count,edge-5-mc.font.width(count),y,0x92dccc,false);
                graphics.drawString(mc.font,mc.font.plainSubstrByWidth(CampaignJournal.quest(tracked,"short").getString(),textWidth),13,y+12,0xe1e1d5,false);
            }
            if(ridingShip){
                var controls=Component.translatable("campaign.rivercraft.hud.controls",CANNON.getTranslatedKeyMessage(),LAMP.getTranslatedKeyMessage(),BELL.getTranslatedKeyMessage());
                graphics.drawString(mc.font,mc.font.plainSubstrByWidth(controls.getString(),textWidth),13,y+(tracked>=0?26:0),cooldown>0?0xaeb4ae:0x8fd3c7,false);
            }
        }
        int bannerY=y+panelH+4;
        if(boss){
            var message=Component.translatable(victory?"campaign.rivercraft.hud.rescue":"campaign.rivercraft.phase."+phase);
            graphics.drawString(mc.font,mc.font.plainSubstrByWidth(message.getString(),width-26),13,bannerY,0xffd98a,false);
            bannerY+=14;
        }
        if(noticeTicks>0 && notice!=null){
            var rows=mc.font.split(notice,width-30);
            for(int i=0;i<Math.min(rows.size(),2);i++)graphics.drawString(mc.font,rows.get(i),13,bannerY+i*10,0xffd98a,true);
        }
    }
}

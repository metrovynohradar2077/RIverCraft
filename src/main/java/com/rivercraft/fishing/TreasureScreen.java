package com.rivercraft.fishing;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Actual reward is granted by the server; all other cards are common writs. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=RiverCraft.ID,value=net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class TreasureScreen extends Screen {
    private static final int W=310,H=174;
    private static final int GOLD=0xfff4cf7a,TEXT=0xfff1e6d2;
    private static final ResourceLocation FRAME=new ResourceLocation(RiverCraft.ID,"textures/gui/treasure.png");
    private static final ResourceLocation GOLD_ICON=new ResourceLocation(RiverCraft.ID,"textures/gui/treasure_gold.png");
    private static final ResourceLocation WRIT=new ResourceLocation(RiverCraft.ID,"textures/gui/treasure_writ.png");
    private static final ArrayDeque<ItemStack> FOCUS_QUEUE = new ArrayDeque<>();
    private static net.minecraft.client.multiplayer.ClientLevel queueWorld;
    private final ItemStack reward;
    private final ResourceLocation art;
    private final boolean denied;
    private final ArrayDeque<ItemStack> pending;
    private final long start=System.nanoTime();
    private Button doneButton;
    private float scale=1F,left,top;
    private TreasureScreen(ItemStack reward, ArrayDeque<ItemStack> pending) {
        super(Component.translatable("rivercraft.treasure.screen_title"));
        this.reward=reward.copy(); this.pending=pending; denied=reward.is(RiverCraft.BAN_SCROLL.get());
        String id=ForgeRegistries.ITEMS.getKey(reward.getItem()).getPath();
        art=denied?WRIT:new ResourceLocation(RiverCraft.ID,"textures/item/"+id+".png");
    }
    public static void show(ItemStack reward) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null || (mc.screen!=null && !(mc.screen instanceof TreasureScreen))) return;
        if(!(reward.is(RiverCraft.BAN_SCROLL.get()) || reward.getItem() instanceof BlockItem bi && bi.getBlock() instanceof PortraitBlock)) return;
        // A second result cannot replace a gold animation that is still playing.
        if(mc.screen instanceof TreasureScreen screen) { screen.pending.addLast(reward.copy()); return; }
        if (!mc.isWindowActive()) {
            if (queueWorld != mc.level) FOCUS_QUEUE.clear();
            queueWorld = mc.level;
            if (FOCUS_QUEUE.size() < 8) FOCUS_QUEUE.addLast(reward.copy());
            return;
        }
        if (queueWorld == mc.level && !FOCUS_QUEUE.isEmpty()) {
            FOCUS_QUEUE.addLast(reward.copy());
            showQueued(mc);
            return;
        }
        mc.setScreen(new TreasureScreen(reward,new ArrayDeque<>()));
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void afterClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || FOCUS_QUEUE.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (queueWorld != mc.level || mc.player == null) {
            FOCUS_QUEUE.clear();
            queueWorld = null;
        } else if (mc.isWindowActive() && mc.screen == null) {
            showQueued(mc);
        }
    }

    private static void showQueued(Minecraft mc) {
        var first = FOCUS_QUEUE.removeFirst();
        var remaining = new ArrayDeque<>(FOCUS_QUEUE);
        FOCUS_QUEUE.clear();
        queueWorld = null;
        mc.setScreen(new TreasureScreen(first,remaining));
    }
    private long elapsed(){return Math.max(0L,System.nanoTime()-start);}
    private boolean canClose(){return TreasureReveal.canClose(elapsed(),!denied);}
    @Override protected void init() {
        scale=Math.max(.1F,Math.min(1F,Math.min((width-8F)/W,(height-8F)/H)));
        left=(width-W*scale)/2F; top=(height-H*scale)/2F;
        int bw=Math.min(116,Math.max(48,(int)(116*scale))), bh=Math.max(14,(int)(20*scale));
        doneButton=addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose())
            .bounds((width-bw)/2,Math.round(top+145*scale),bw,bh).build());
        updateButton();
    }
    private void updateButton(){
        if(doneButton!=null){
            doneButton.active=canClose();
            doneButton.setMessage(Component.translatable(TreasureReveal.finished(elapsed(),!denied)?"gui.done":denied?"rivercraft.treasure.skip":"rivercraft.treasure.revealing"));
        }
    }
    @Override public void tick(){super.tick();updateButton();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean shouldCloseOnEsc(){return canClose();}
    @Override public void onClose(){
        if(!canClose())return;
        if(minecraft!=null && minecraft.level!=null && minecraft.player!=null && !pending.isEmpty()) {
            minecraft.setScreen(new TreasureScreen(pending.removeFirst(),pending));
        } else super.onClose();
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick){
        renderBackground(g);
        long elapsed=elapsed();
        boolean done=TreasureReveal.finished(elapsed,!denied);
        updateButton();
        g.pose().pushPose(); g.pose().translate(left,top,0); g.pose().scale(scale,scale,1);
        try {
            g.blit(FRAME,0,0,0,0,W,H,W,H);
            centered(g,title,W/2,10,280,GOLD);
            double x=TreasureReveal.cardLeftExact(elapsed,!denied);
            for(int i=TreasureReveal.firstCard(x);i<=TreasureReveal.lastCard(x);i++) {
                double card=x+i*TreasureReveal.PITCH;
                if(card+TreasureReveal.SIZE<=TreasureReveal.LEFT || card>=TreasureReveal.RIGHT) continue;
                drawCard(g,card,i==0?art:WRIT,i==0&&!denied);
            }
            g.fill(W/2-2,31,W/2+2,36,GOLD); g.fill(W/2-1,36,W/2+1,39,GOLD);
            g.fill(W/2-2,110,W/2+2,115,GOLD); g.fill(W/2-1,107,W/2+1,110,GOLD);
            if(done) {
                int accent=denied?0xfff08b83:GOLD;
                g.renderOutline(TreasureReveal.END-2,39,68,68,accent);
                if(!denied) {
                    g.renderOutline(TreasureReveal.END-3,38,70,70,0xff9d6b32);
                    g.pose().pushPose(); g.pose().translate(17,117,0); g.pose().scale(.5F,.5F,1);
                    g.blit(GOLD_ICON,0,0,0,0,32,32,32,32); g.pose().popPose();
                }
                centered(g,reward.getHoverName(),W/2,119,denied?280:246,accent);
                centered(g,Component.translatable(denied?"rivercraft.treasure.denied":"rivercraft.treasure.gold_received"),W/2,132,280,TEXT);
            } else {
                centered(g,Component.translatable("rivercraft.treasure.revealing"),W/2,124,280,TEXT);
            }
        } finally {g.pose().popPose();}
        super.render(g,mouseX,mouseY,partialTick);
    }
    private void drawCard(GuiGraphics g,double card,ResourceLocation texture,boolean gold){
        int l=Math.max(TreasureReveal.LEFT,(int)Math.ceil(card));
        int r=Math.min(TreasureReveal.RIGHT,(int)Math.floor(card+TreasureReveal.SIZE));
        if(r<=l)return;
        int border=gold?0xffd8a84f:0xff70534a;
        g.fill(l,38,r,108,gold?0xff39291d:0xff241e2a);
        g.fill(l,38,r,39,border);g.fill(l,107,r,108,border);
        if(card>=TreasureReveal.LEFT)g.fill(l,38,l+1,108,border);
        if(card+TreasureReveal.SIZE<=TreasureReveal.RIGHT)g.fill(r-1,38,r,108,border);
        // Crop both edges in texture coordinates; keep the fractional card position.
        int u0=TreasureReveal.cropStart(card),u1=TreasureReveal.cropEnd(card);
        if(u1>u0){
            g.pose().pushPose(); g.pose().translate(card,41,0); g.pose().scale(.5F,.5F,1);
            g.blit(texture,u0,0,u0,0,u1-u0,128,128,128);
            g.pose().popPose();
        }
    }
    private void centered(GuiGraphics g,Component text,int x,int y,int max,int color){
        int w=font.width(text); if(w==0)return;
        float s=Math.min(1F,max/(float)w);
        g.pose().pushPose(); g.pose().translate(x-w*s/2F,y,0); g.pose().scale(s,s,1);
        g.drawString(font,text,0,0,color,false); g.pose().popPose();
    }
}

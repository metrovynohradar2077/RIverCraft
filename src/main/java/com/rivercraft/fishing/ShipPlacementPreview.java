package com.rivercraft.fishing;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,value=Dist.CLIENT)
public final class ShipPlacementPreview {
    private static final MultiBufferSource.BufferSource BUFFER=MultiBufferSource.immediate(new BufferBuilder(2048));
    private static FishingShip hull;
    private ShipPlacementPreview(){}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)return;
        var client=Minecraft.getInstance();
        var player=client.player;
        if(player==null || player.isSpectator() || client.screen!=null){hull=null;return;}
        var held=player.getMainHandItem();
        if(!(held.getItem() instanceof ShipKit) && held.isEmpty())held=player.getOffhandItem();
        if(!(held.getItem() instanceof ShipKit kit)){hull=null;return;}
        if(hull==null || hull.level()!=player.level() || hull.tier()!=kit.tier())hull=kit.prototype(player.level());
        if(hull==null || !(client.getEntityRenderDispatcher().getRenderer(hull) instanceof ShipRenderer renderer))return;
        var plan=kit.plan(player,held,hull,ShipKit.target(player),player.getYRot());
        var relative=plan.position().subtract(event.getCamera().getPosition());
        var pose=event.getPoseStack();
        pose.pushPose();
        pose.translate(relative.x,relative.y,relative.z);
        boolean valid=plan.problem()==null;
        try{
            RenderSystem.setShaderColor(valid?.38f:1f,valid?1f:.30f,valid?.46f:.30f,.43f);
            renderer.renderPreview(kit.tier(),plan.yaw(),event.getPartialTick(),pose,BUFFER);
            BUFFER.endBatch();
        }finally{
            RenderSystem.setShaderColor(1,1,1,1);
            pose.popPose();
        }
    }
}

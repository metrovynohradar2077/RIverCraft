package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public final class KrakenRenderer extends EntityRenderer<Kraken> {
    private static final ResourceLocation TEXTURE=new ResourceLocation(RiverCraft.ID,"textures/entity/kraken.png");
    private final KrakenModel model;
    public KrakenRenderer(EntityRendererProvider.Context context){super(context);model=new KrakenModel(context.bakeLayer(KrakenModel.LAYER));shadowRadius=18.0F;}
    @Override public void render(Kraken entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        model.setupAnim(entity,0,0,entity.tickCount+partial,yaw,0);
        pose.pushPose();
        // Authored coordinates are blocks; entity models normally render them at 1/16 scale.
        pose.scale(16.0F,16.0F,16.0F);
        model.renderToBuffer(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),light,OverlayTexture.NO_OVERLAY,1,1,1,1);
        model.renderEyes(pose,buffers.getBuffer(RenderType.eyes(TEXTURE)),OverlayTexture.NO_OVERLAY);
        pose.popPose();super.render(entity,yaw,partial,pose,buffers,light);
    }
    @Override public ResourceLocation getTextureLocation(Kraken entity){return TEXTURE;}
    @Override public boolean shouldRender(Kraken entity,net.minecraft.client.renderer.culling.Frustum frustum,double x,double y,double z){return true;}
}

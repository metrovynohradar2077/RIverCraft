package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

public final class CampaignRaiderRenderer extends EntityRenderer<CampaignRaider> {
    public CampaignRaiderRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=2;}
    @Override public void render(CampaignRaider entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        pose.pushPose();pose.mulPose(Axis.YP.rotationDegrees(180-entity.getYRot()));pose.translate(-1.5,0,-2.5);
        var renderer=Minecraft.getInstance().getBlockRenderer();
        for(int z=0;z<5;z++)for(int x=0;x<3;x++){
            if((z==0||z==4)&&x!=1)continue;
            pose.pushPose();pose.translate(x,0,z);renderer.renderSingleBlock(Blocks.DARK_OAK_PLANKS.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);pose.popPose();
        }
        for(int y=1;y<=3;y++){
            pose.pushPose();pose.translate(1,y,2);renderer.renderSingleBlock(Blocks.DARK_OAK_LOG.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);pose.popPose();
        }
        for(int y=2;y<=3;y++)for(int z=1;z<=3;z++){
            pose.pushPose();pose.translate(1.05,y,z);renderer.renderSingleBlock(Blocks.BLACK_WOOL.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);pose.popPose();
        }
        pose.popPose();super.render(entity,yaw,partial,pose,buffers,light);
    }
    @Override public ResourceLocation getTextureLocation(CampaignRaider entity){return new ResourceLocation("textures/block/dark_oak_planks.png");}
}

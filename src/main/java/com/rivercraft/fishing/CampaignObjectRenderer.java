package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class CampaignObjectRenderer extends EntityRenderer<CampaignObject> {
    public CampaignObjectRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=.35F;}
    @Override public void render(CampaignObject entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        pose.pushPose();
        if(entity.kind().equals("post")){
            pose.translate(0,.09,0);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(.8f,.8f,.8f);
            Minecraft.getInstance().getItemRenderer().renderStatic(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEAD),
                net.minecraft.world.item.ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,buffers,entity.level(),0);
            pose.popPose();super.render(entity,yaw,partial,pose,buffers,light);return;
        }
        boolean shoreClue=entity.kind().equals("ship_log");
        if(shoreClue)pose.translate(-.5,0,-.5);
        else{
            pose.translate(-.5,.15+Math.sin((entity.tickCount+partial)*.08)*.08,-.5);
            pose.mulPose(Axis.YP.rotationDegrees((entity.tickCount+partial)*1.2F));
        }
        Block block=switch(entity.kind()){
            case "journal","ship_log","guard_journal","archive","hospital_record","token_register","boatman_journal"->Blocks.LECTERN;
            case "portrait","captain_frame","memorial_frame","gallery_table"->Blocks.DARK_OAK_PLANKS;
            case "bell","crown_bell","signal_drum","tone_buoy","call_buoy"->Blocks.BELL;
            case "cargo_lock","supply","chest"->Blocks.CHEST;
            case "lamp","light_echo","lower_fire","upper_fire","signal_glass"->Blocks.LANTERN;
            case "air_pipe","hose","pump"->Blocks.COPPER_BLOCK;
            case "pennant_slot","pennant","false_beacon"->Blocks.RED_WOOL;
            default->Blocks.PRISMARINE;
        };
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(entity.kind().equals("ship_log")?block.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.HAS_BOOK,true):block.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();super.render(entity,yaw,partial,pose,buffers,light);
    }
    @Override public ResourceLocation getTextureLocation(CampaignObject entity){return new ResourceLocation("textures/block/prismarine.png");}
}

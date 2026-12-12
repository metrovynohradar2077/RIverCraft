package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Sixty-block leviathan. Geometry is authored in block units (renderer scale = 16). */
public final class KrakenModel extends EntityModel<Kraken> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(new ResourceLocation(RiverCraft.ID,"kraken"),"main");
    private static final int ARM_SEGMENTS=16;
    private final ModelPart root;
    private final List<ModelPart> arms=new ArrayList<>();
    private final List<ModelPart> eyes=new ArrayList<>();
    public KrakenModel(ModelPart root){
        super(RenderType::entityCutoutNoCull);this.root=root;
        root.getChild("body");root.getChild("head");
        for(int arm=0;arm<8;arm++)for(int segment=0;segment<ARM_SEGMENTS;segment++)arms.add(root.getChild("arm_"+arm+"_"+segment));
        for(String name:List.of("eye_l","eye_r","eye_l2","eye_r2","eye_l3","eye_r3"))eyes.add(root.getChild(name));
    }
    public static LayerDefinition createBodyLayer(){
        MeshDefinition mesh=new MeshDefinition();PartDefinition root=mesh.getRoot();
        // A tall, asymmetrical mantle: the visible silhouette reaches exactly sixty blocks.
        root.addOrReplaceChild("body",CubeListBuilder.create().texOffs(0,0)
            .addBox(-10.0F,24.0F,-8.0F,20.0F,25.0F,16.0F)
            .texOffs(72,0).addBox(-12.0F,15.0F,-9.0F,24.0F,15.0F,18.0F)
            .texOffs(160,0).addBox(-8.0F,45.0F,-6.5F,16.0F,11.0F,13.0F)
            .texOffs(224,0).addBox(-6.0F,55.0F,-5.0F,12.0F,4.0F,10.0F)
            .texOffs(288,0).addBox(-2.0F,58.0F,-2.0F,4.0F,2.0F,4.0F),PartPose.ZERO);
        root.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,64)
            .addBox(-11.0F,9.0F,-10.0F,22.0F,15.0F,19.0F)
            .texOffs(96,64).addBox(-11.5F,17.0F,-10.8F,23.0F,4.0F,3.0F)
            .texOffs(192,64).addBox(-9.0F,7.5F,-10.5F,18.0F,2.5F,4.0F)
            .texOffs(256,64).addBox(-8.0F,8.0F,-11.2F,16.0F,7.0F,2.5F)
            .texOffs(128,192).addBox(-6.5F,9.0F,-12.0F,13.0F,5.5F,1.0F),PartPose.ZERO);
        // Layered bone armour and gill scars break up the huge mantle at combat distance.
        for(int i=0;i<6;i++){
            float y=27.0F+i*3.7F,width=9.8F-i*.55F;
            root.addOrReplaceChild("rib_l_"+i,CubeListBuilder.create().texOffs(320,0)
                .addBox(-width-1.0F,y,-8.9F,2.0F,1.0F,2.0F)
                .addBox(-width-1.8F,y+.6F,-7.8F,1.0F,2.2F,1.2F),PartPose.rotation(0,0,-.12F));
            root.addOrReplaceChild("rib_r_"+i,CubeListBuilder.create().texOffs(352,0)
                .addBox(width-1.0F,y,-8.9F,2.0F,1.0F,2.0F)
                .addBox(width+.8F,y+.6F,-7.8F,1.0F,2.2F,1.2F),PartPose.rotation(0,0,.12F));
        }
        for(int i=0;i<5;i++){
            root.addOrReplaceChild("scar_"+i,CubeListBuilder.create().texOffs(0,192+(i%2)*32)
                .addBox(-5.5F+i*2.4F,31.0F+i*3.2F,-8.35F,.65F,5.0F,.45F),PartPose.rotation(0,0,i%2==0?-.22F:.18F));
        }
        // Crown horns and hooked lateral fins.
        for(int side=-1;side<=1;side+=2){
            String suffix=side<0?"l":"r";
            root.addOrReplaceChild("horn_"+suffix,CubeListBuilder.create().texOffs(320,32)
                .addBox(side<0?-9.0F:6.0F,47.0F,-3.0F,3.0F,10.0F,4.0F)
                .addBox(side<0?-11.0F:8.0F,54.0F,-3.5F,3.0F,5.0F,3.0F),PartPose.rotation(0,0,side*.18F));
            root.addOrReplaceChild("fin_"+suffix,CubeListBuilder.create().texOffs(384,32)
                .addBox(side<0?-17.0F:12.0F,22.0F,-2.0F,5.0F,13.0F,5.0F)
                .texOffs(320,64).addBox(side<0?-19.0F:16.0F,29.0F,-2.5F,3.0F,6.0F,3.0F),PartPose.rotation(0,0,side*.32F));
        }
        // Six cold, narrow eyes; separate parts receive an emissive render pass.
        eye(root,"eye_l",-8.5F,17.8F,-11.25F,3.6F,.8F,0);
        eye(root,"eye_r",4.9F,17.8F,-11.25F,3.6F,.8F,32);
        eye(root,"eye_l2",-7.5F,14.8F,-11.55F,2.8F,.65F,64);
        eye(root,"eye_r2",4.7F,14.8F,-11.55F,2.8F,.65F,96);
        eye(root,"eye_l3",-5.8F,12.3F,-11.75F,2.0F,.55F,128);
        eye(root,"eye_r3",3.8F,12.3F,-11.75F,2.0F,.55F,160);
        // Uneven bone fangs surround a genuinely deep, dark mouth.
        for(int i=0;i<7;i++){
            float x=-6.0F+i*2.0F,height=1.3F+(i%3)*.55F;
            root.addOrReplaceChild("fang_top_"+i,CubeListBuilder.create().texOffs(320,96)
                .addBox(x,13.9F-height,-12.35F,.85F,height,.8F),PartPose.ZERO);
            if(i!=3)root.addOrReplaceChild("fang_bottom_"+i,CubeListBuilder.create().texOffs(352,96)
                .addBox(x+.35F,9.0F,-12.35F,.75F,1.0F+(i%2)*.55F,.8F),PartPose.ZERO);
        }
        for(int arm=0;arm<8;arm++)for(int segment=0;segment<ARM_SEGMENTS;segment++){
            float radius=3.6F-segment*.18F;
            CubeListBuilder cubes=CubeListBuilder.create().texOffs((segment%4)*64,256+(arm%2)*64)
                .addBox(-radius,-radius,-radius,radius*2,radius*2,radius*2);
            if(segment>1&&segment%2==0)cubes.texOffs(0,448)
                .addBox(-radius*.65F,-radius-.20F,-radius*.65F,radius*1.3F,.30F,radius*1.3F);
            if(segment>2&&segment%4==1)cubes.texOffs(320,128)
                .addBox(-.45F,radius-.1F,-.45F,.9F,1.8F+segment*.06F,.9F);
            root.addOrReplaceChild("arm_"+arm+"_"+segment,cubes,PartPose.ZERO);
        }
        return LayerDefinition.create(mesh,512,512);
    }
    private static void eye(PartDefinition root,String name,float x,float y,float z,float width,float height,int uv){
        root.addOrReplaceChild(name,CubeListBuilder.create().texOffs(320+uv%128,192+(uv/128)*16)
            .addBox(x,y,z,width,height,.4F),PartPose.ZERO);
    }
    @Override public void setupAnim(Kraken entity,float limbSwing,float limbSwingAmount,float age,float headYaw,float headPitch){
        int phase=entity.phase();float time=age*.045F;
        for(int arm=0;arm<8;arm++){
            double angle=arm*Math.PI/4+.08*Math.sin(time*.55+arm);
            for(int segment=0;segment<ARM_SEGMENTS;segment++){
                ModelPart part=arms.get(arm*ARM_SEGMENTS+segment);
                double reach=6.5+segment*1.45;
                double curl=Math.sin(time+arm*.83+segment*.34)*(phase>=1?.82:.42);
                part.x=(float)(Math.cos(angle+curl*.075)*reach);
                part.z=(float)(Math.sin(angle+curl*.075)*reach);
                part.y=(float)Math.max(.85F,10.0-segment*.55+Math.sin(time*1.25+arm+segment*.48)*(phase>=2?2.2:1.1));
                part.yRot=(float)-angle;part.xRot=(float)(curl*.20);part.zRot=(float)(Math.sin(time+segment*.3)*.10);
            }
        }
        root.getChild("body").y=(float)(Math.sin(time*.7)*.25F);
        root.getChild("head").yRot=(float)Math.toRadians(headYaw*.20F);
    }
    @Override public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer consumer,
                                         int light,int overlay,float red,float green,float blue,float alpha){
        root.render(pose,consumer,light,overlay,red,green,blue,alpha);
    }
    public void renderEyes(com.mojang.blaze3d.vertex.PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer consumer,int overlay){
        for(ModelPart eye:eyes)eye.render(pose,consumer,0xF000F0,overlay,1,1,1,1);
    }
}

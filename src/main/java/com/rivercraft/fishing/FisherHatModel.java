package com.rivercraft.fishing;

import java.util.EnumMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** Slot-specific geometry. No helmet cube surrounds the face. */
public final class FisherHatModel extends HumanoidModel<LivingEntity> {
    private FisherHatModel(EquipmentSlot slot) { super(layer(slot).bakeRoot()); }
    private static LayerDefinition layer(EquipmentSlot slot) {
        MeshDefinition mesh=HumanoidModel.createMesh(new CubeDeformation(.32F),0);
        var root=mesh.getRoot();
        if(slot==EquipmentSlot.HEAD) {
            root.addOrReplaceChild("head",CubeListBuilder.create()
                // Head top is y=-8; all geometry stays above the face.
                .texOffs(64,44).addBox(-7,-9.3F,-7,14,1,14)
                .texOffs(64,0).addBox(-5,-12.3F,-5,10,3,10)
                .texOffs(64,15).addBox(-4,-13.3F,-4,8,1,8)
                .texOffs(64,27).addBox(-5,-10.3F,-5,10,1,10,new CubeDeformation(.10F,0,.10F)),PartPose.ZERO);
            root.addOrReplaceChild("hat",CubeListBuilder.create(),PartPose.ZERO);
            root.getChild("head").addOrReplaceChild("feather",CubeListBuilder.create()
                .texOffs(104,0).addBox(-.5F,-4,-.5F,1,4,1),PartPose.offsetAndRotation(4.6F,-10.5F,.5F,.22F,0,.48F));
        } else if(slot==EquipmentSlot.CHEST) {
            var body=root.getChild("body");
            body.addOrReplaceChild("pockets",CubeListBuilder.create()
                .texOffs(0,34).addBox(-3.8F,4,-3.6F,3,4,1)
                .texOffs(9,34).addBox(.8F,4,-3.6F,3,4,1)
                .texOffs(18,34).addBox(-3.9F,3.5F,-3.8F,3,1,1)
                .texOffs(18,34).addBox(.9F,3.5F,-3.8F,3,1,1)
                .texOffs(28,34).addBox(-3.5F,5,2.4F,7,6,2),PartPose.ZERO);
            root.getChild("right_arm").addOrReplaceChild("pauldron",CubeListBuilder.create()
                .texOffs(0,0).addBox(-3.65F,-2.35F,-2.65F,5,3,5)
                .texOffs(24,0).addBox(-3.8F,.35F,-2.5F,5,2,5),PartPose.ZERO);
            root.getChild("left_arm").addOrReplaceChild("pauldron",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.35F,-2.35F,-2.65F,5,3,5)
                .texOffs(24,0).addBox(-1.2F,.35F,-2.5F,5,2,5),PartPose.ZERO);
            root.getChild("right_arm").addOrReplaceChild("cuff",CubeListBuilder.create().texOffs(0,48).addBox(-3.5F,7,-2.5F,5,2,5),PartPose.ZERO);
            root.getChild("left_arm").addOrReplaceChild("cuff",CubeListBuilder.create().texOffs(0,48).addBox(-1.5F,7,-2.5F,5,2,5),PartPose.ZERO);
        } else if(slot==EquipmentSlot.LEGS) {
            // Upper legs only with the matching boots. Separate cloth extension when worn alone.
            root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(16,0).addBox(-4,10,-2,8,2,4,new CubeDeformation(.12F,0,.12F)),PartPose.ZERO);
            for(String name:new String[]{"right_leg","left_leg"}) {
                var leg=root.addOrReplaceChild(name,CubeListBuilder.create()
                    .texOffs(0,16).addBox(-2,0,-2,4,7,4,new CubeDeformation(.12F,0,.12F))
                    .texOffs(0,34).addBox(-1.5F,3.7F,-2.7F,3,3,1),
                    PartPose.offset(name.equals("right_leg")?-1.9F:1.9F,12,0));
                leg.addOrReplaceChild("lower_cloth",CubeListBuilder.create()
                    .texOffs(32,16).addBox(-2,7,-2,4,5,4,new CubeDeformation(.12F,0,.12F)),PartPose.ZERO);
                leg.addOrReplaceChild("thigh_pouch",CubeListBuilder.create()
                    .texOffs(12,34).addBox(name.equals("right_leg")?-2.7F:1.7F,.8F,-1.5F,1,3,3),PartPose.ZERO);
            }
        } else if(slot==EquipmentSlot.FEET) {
            // Boot starts below the leggings (7.00); separate vertical ranges.
            for(String name:new String[]{"right_leg","left_leg"}) {
                root.addOrReplaceChild(name,CubeListBuilder.create()
                    .texOffs(0,16).addBox(-2,7.02F,-2,4,5,4,new CubeDeformation(.18F,0,.18F))
                    .texOffs(0,48).addBox(-2,7.02F,-2,4,1,4,new CubeDeformation(.28F,0,.28F))
                    .texOffs(22,48).addBox(-2,10.5F,-3,4,1,5,new CubeDeformation(.23F,0,.23F))
                    .texOffs(42,48).addBox(-2,11.5F,-3,4,1,5,new CubeDeformation(.26F,0,.26F)),
                    PartPose.offset(name.equals("right_leg")?-1.9F:1.9F,12,0));
            }
        }
        return LayerDefinition.create(mesh,slot==EquipmentSlot.HEAD?128:64,64);
    }
    public static final class Extension implements IClientItemExtensions {
        private final EnumMap<EquipmentSlot,FisherHatModel> models=new EnumMap<>(EquipmentSlot.class);
        @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original) {
            FisherHatModel model=models.computeIfAbsent(slot,FisherHatModel::new);
            model.young=original.young;
            model.head.copyFrom(original.head); model.hat.copyFrom(original.hat); model.body.copyFrom(original.body);
            model.rightArm.copyFrom(original.rightArm); model.leftArm.copyFrom(original.leftArm);
            model.rightLeg.copyFrom(original.rightLeg); model.leftLeg.copyFrom(original.leftLeg);
            model.setAllVisible(false);
            switch(slot) {
                case HEAD -> model.head.visible=true;
                case CHEST -> {model.body.visible=true;model.rightArm.visible=true;model.leftArm.visible=true;}
                case LEGS -> {
                    model.body.visible=!entity.getItemBySlot(EquipmentSlot.CHEST).is(RiverCraft.FISHER_CHEST.get());
                    model.rightLeg.visible=true;model.leftLeg.visible=true;
                    boolean cloth=!entity.getItemBySlot(EquipmentSlot.FEET).is(RiverCraft.FISHER_BOOTS.get());
                    model.rightLeg.getChild("lower_cloth").visible=cloth;
                    model.leftLeg.getChild("lower_cloth").visible=cloth;
                }
                case FEET -> {model.rightLeg.visible=true;model.leftLeg.visible=true;}
                default -> {}
            }
            return model;
        }
        // Forge's armor layer calls this generic hook; return our actual mesh explicitly.
        @Override public Model getGenericArmorModel(LivingEntity entity,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original) {
            return getHumanoidArmorModel(entity,stack,slot,original);
        }
    }
}

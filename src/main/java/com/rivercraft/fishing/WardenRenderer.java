package com.rivercraft.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.DrownedRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Drowned;

public final class WardenRenderer extends DrownedRenderer {
    private static final ResourceLocation SKIN=new ResourceLocation(RiverCraft.ID,"textures/entity/drowned_warden.png");
    private static final net.minecraft.client.renderer.RenderType EYES = net.minecraft.client.renderer.RenderType.eyes(
        new ResourceLocation(RiverCraft.ID,"textures/entity/drowned_warden_eyes.png"));
    public WardenRenderer(EntityRendererProvider.Context context) {
        super(context);
        layers.removeIf(layer -> layer instanceof net.minecraft.client.renderer.entity.layers.DrownedOuterLayer<?>);
        addLayer(new net.minecraft.client.renderer.entity.layers.EyesLayer<Drowned, net.minecraft.client.model.DrownedModel<Drowned>>(this) {
            @Override public net.minecraft.client.renderer.RenderType renderType() { return EYES; }
        });
    }
    @Override public ResourceLocation getTextureLocation(Drowned mob) { return SKIN; }
    @Override protected void scale(Drowned mob,PoseStack pose,float partial) {
        super.scale(mob,pose,partial); pose.scale(1.18F,1.18F,1.18F);
    }
}

package com.rivercraft.fishing;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;

public final class CampaignNpcRenderer extends VillagerRenderer {
    private static final ResourceLocation TEXTURE=new ResourceLocation(RiverCraft.ID,"textures/entity/campaign_npc.png");
    public CampaignNpcRenderer(EntityRendererProvider.Context context){super(context);}
    @Override public ResourceLocation getTextureLocation(Villager entity){return TEXTURE;}
}

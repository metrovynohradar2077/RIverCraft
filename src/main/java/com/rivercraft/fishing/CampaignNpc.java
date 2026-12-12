package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class CampaignNpc extends Villager {
    private static final EntityDataAccessor<String> ROLE=SynchedEntityData.defineId(CampaignNpc.class,EntityDataSerializers.STRING);
    private UUID teamId;
    public CampaignNpc(EntityType<? extends Villager> type,Level level){super(type,level);setNoAi(true);setInvulnerable(true);}
    public CampaignNpc(Level level,UUID team,String role){
        this(CampaignRegistration.NPC.get(),level);this.teamId=team;entityData.set(ROLE,role);
        setCustomName(Component.translatable("campaign.rivercraft.npc."+role));setCustomNameVisible(true);setPersistenceRequired();
    }
    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(ROLE,"N_ALMA");}
    public String role(){return entityData.get(ROLE);}
    public UUID teamId(){return teamId;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean hurt(DamageSource source,float amount){return false;}
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(player instanceof ServerPlayer server){CampaignEvents.useNpc(server,this);return InteractionResult.CONSUME;}
        return InteractionResult.PASS;
    }
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putString("CampaignRole",role());if(teamId!=null)tag.putUUID("CampaignTeam",teamId);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);entityData.set(ROLE,tag.getString("CampaignRole"));teamId=tag.hasUUID("CampaignTeam")?tag.getUUID("CampaignTeam"):null;
        setCustomName(Component.translatable("campaign.rivercraft.npc."+role()));setCustomNameVisible(true);setNoAi(true);setInvulnerable(true);
    }
}

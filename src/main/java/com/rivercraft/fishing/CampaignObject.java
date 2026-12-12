package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;

/** A visible, team-owned campaign interaction. Server logic never trusts the client. */
public final class CampaignObject extends Entity {
    private static final EntityDataAccessor<String> KIND=SynchedEntityData.defineId(CampaignObject.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SEQ=SynchedEntityData.defineId(CampaignObject.class,EntityDataSerializers.INT);
    private UUID teamId;
    private int attempt;
    public CampaignObject(EntityType<?> type,Level level){super(type,level);this.noPhysics=true;this.setInvulnerable(true);}
    public CampaignObject(Level level,UUID team,String kind,int seq){
        this(CampaignRegistration.OBJECT.get(),level);this.teamId=team;entityData.set(KIND,kind);entityData.set(SEQ,seq);
        setCustomName(Component.translatable("campaign.rivercraft.object."+kind));setCustomNameVisible(true);
    }
    @Override protected void defineSynchedData(){entityData.define(KIND,"marker");entityData.define(SEQ,0);}
    public String kind(){return entityData.get(KIND);}
    public int seq(){return entityData.get(SEQ);}
    public UUID teamId(){return teamId;}
    public int attempt(){return attempt;}
    public void attempt(int value){attempt=value;}
    @Override public boolean isPickable(){return true;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean hurt(DamageSource source,float amount){return false;}
    @Override public InteractionResult interact(Player player,InteractionHand hand){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(player instanceof ServerPlayer server){CampaignEvents.useObject(server,this);return InteractionResult.CONSUME;}
        return InteractionResult.PASS;
    }
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<256*256;}
    @Override protected void addAdditionalSaveData(CompoundTag tag){
        tag.putString("CampaignKind",kind());tag.putInt("CampaignSeq",seq());if(teamId!=null)tag.putUUID("CampaignTeam",teamId);tag.putInt("CampaignAttempt",attempt);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){
        entityData.set(KIND,tag.getString("CampaignKind"));entityData.set(SEQ,tag.getInt("CampaignSeq"));
        teamId=tag.hasUUID("CampaignTeam")?tag.getUUID("CampaignTeam"):null;attempt=tag.getInt("CampaignAttempt");
        setCustomName(Component.translatable("campaign.rivercraft.object."+kind()));setCustomNameVisible(true);
    }
}

package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

public final class CampaignRaider extends Monster {
    private UUID teamId;private String encounter="patrol";private int attempt;
    public CampaignRaider(EntityType<? extends Monster> type,Level level){super(type,level);setNoAi(true);setPersistenceRequired();}
    public CampaignRaider(Level level,UUID team,String encounter,int attempt){
        this(CampaignRegistration.RAIDER.get(),level);this.teamId=team;this.encounter=encounter;this.attempt=attempt;
        setCustomName(Component.translatable("campaign.rivercraft.raider."+encounter));setCustomNameVisible(true);
    }
    public static AttributeSupplier.Builder attributes(){return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,100).add(Attributes.ARMOR,4).add(Attributes.MOVEMENT_SPEED,0);}
    public UUID teamId(){return teamId;}public String encounter(){return encounter;}public int attempt(){return attempt;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public void tick(){
        super.tick();if(level().isClientSide)return;
        setYRot(getYRot()+.12F);
        if(tickCount%120==0){
            level().playSound(null,blockPosition(),SoundEvents.GENERIC_EXPLODE,getSoundSource(),1.2F,.7F);
            for(FishingShip ship:level().getEntitiesOfClass(FishingShip.class,getBoundingBox().inflate(28,8,28),s->CampaignEvents.shipTeam(s)==teamId))
                ship.hurt(damageSources().mobAttack(this),6);
        }
    }
    @Override public void die(DamageSource source){
        if(!level().isClientSide&&!isDeadOrDying())CampaignEvents.raiderDeath(this,source.getEntity() instanceof ServerPlayer p?p:null);
        super.die(source);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);if(teamId!=null)tag.putUUID("CampaignTeam",teamId);tag.putString("Encounter",encounter);tag.putInt("Attempt",attempt);}
    @Override public void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);teamId=tag.hasUUID("CampaignTeam")?tag.getUUID("CampaignTeam"):null;encounter=tag.getString("Encounter");attempt=tag.getInt("Attempt");setNoAi(true);}
}

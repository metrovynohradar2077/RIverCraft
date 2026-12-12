package com.rivercraft.fishing;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

public final class CampaignCannonball extends ThrowableProjectile implements net.minecraft.world.entity.projectile.ItemSupplier {
    public CampaignCannonball(EntityType<? extends CampaignCannonball> type,Level level){super(type,level);}
    public CampaignCannonball(Level level,ServerPlayer owner){this(CampaignRegistration.CANNONBALL.get(),level);setOwner(owner);}
    @Override protected void defineSynchedData(){}
    @Override public void tick(){
        super.tick();setDeltaMovement(getDeltaMovement().add(0,-.025,0));
        if(level().isClientSide&&tickCount%2==0)level().addParticle(ParticleTypes.SMOKE,getX(),getY(),getZ(),0,0,0);
        if(isInWater()||tickCount>100)discard();
    }
    @Override protected void onHitEntity(EntityHitResult hit){
        super.onHitEntity(hit);
        if(!level().isClientSide){
            if(hit.getEntity() instanceof Kraken kraken)kraken.hurt(damageSources().thrown(this,getOwner()),40);
            else if(hit.getEntity() instanceof CampaignRaider raider)raider.hurt(damageSources().thrown(this,getOwner()),45);
            discard();
        }
    }
    @Override protected void onHitBlock(BlockHitResult hit){super.onHitBlock(hit);if(!level().isClientSide)discard();}
    @Override protected float getGravity(){return 0;}
    @Override public net.minecraft.world.item.ItemStack getItem(){return new net.minecraft.world.item.ItemStack(CampaignRegistration.CANNONBALL_ITEM.get());}
}

package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The campaign leviathan: sixty blocks tall and wide, server-owned phases and persistent victory. */
public final class Kraken extends Monster {
    private static final EntityDataAccessor<Integer> PHASE=SynchedEntityData.defineId(Kraken.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SEPARATED=SynchedEntityData.defineId(Kraken.class,EntityDataSerializers.BOOLEAN);
    private final ServerBossEvent boss=new ServerBossEvent(Component.translatable("entity.rivercraft.kraken"),BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.NOTCHED_20);
    private UUID teamId;
    private int attempt;
    private int attackClock;
    public Kraken(EntityType<? extends Monster> type,Level level){
        super(type,level);setNoAi(true);setPersistenceRequired();boss.setDarkenScreen(true);boss.setPlayBossMusic(false);this.setInvulnerable(false);
    }
    public Kraken(Level level,UUID team,int attempt){
        this(CampaignRegistration.KRAKEN.get(),level);this.teamId=team;this.attempt=attempt;
    }
    public static AttributeSupplier.Builder attributes(){
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,1200).add(Attributes.ARMOR,8)
            .add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,0).add(Attributes.FOLLOW_RANGE,320);
    }
    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(PHASE,0);entityData.define(SEPARATED,false);}
    public int phase(){return entityData.get(PHASE);}
    public void phase(int value){entityData.set(PHASE,value);entityData.set(SEPARATED,value>0);}
    public UUID teamId(){return teamId;}
    public int attempt(){return attempt;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean canBreatheUnderwater(){return true;}
    @Override protected boolean canRide(Entity vehicle){return false;}
    @Override public boolean hurt(DamageSource source,float amount){
        if(level().isClientSide||isDeadOrDying())return false;
        CampaignWorldData.Team team=teamId==null?null:CampaignWorldData.get(level().getServer()).team(teamId);
        if(team!=null){
            if(!team.separationCommitted||team.victoryCommitted)return false;
            if(phase()==2&&!team.lampOn)return false;
            if(phase()==3&&(team.lampOn||team.battleTicks<300))return false;
        }else if(!entityData.get(SEPARATED))return false;
        float applied=Math.min(amount,48);
        boolean result=super.hurt(source,applied);
        if(result&&!isDeadOrDying()){
            float fraction=getHealth()/getMaxHealth();
            if(phase()==1&&fraction<=.66)phase(2);
            else if(phase()==2&&fraction<=.33){phase(3);if(team!=null){team.battleTicks=0;CampaignWorldData.get(level().getServer()).setDirty();}}
            boss.setProgress(fraction);
        }
        return result;
    }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide)return;
        attackClock++;
        boss.setProgress(getHealth()/getMaxHealth());
        if(teamId!=null&&level().getServer()!=null){
            var data=CampaignWorldData.get(level().getServer());var team=data.team(teamId);
            if(team==null){discard();return;}
            if(team.victoryCommitted){discard();return;}
            if(team.activeQuest.equals("Q10b"))team.battleTicks++;
            if(attackClock%20==0)for(ServerPlayer player:level().getServer().getPlayerList().getPlayers()){
                if(team.members.contains(player.getUUID())&&player.level()==level()&&distanceToSqr(player)<320*320)boss.addPlayer(player);else boss.removePlayer(player);
            }
            if(attackClock%100==0&&phase()>0){
                level().playSound(null,blockPosition(),SoundEvents.ELDER_GUARDIAN_CURSE,getSoundSource(),2.0F,.45F);
                for(FishingShip ship:level().getEntitiesOfClass(FishingShip.class,getBoundingBox().inflate(32,12,32),s->CampaignEvents.shipTeam(s)==teamId)){
                    ship.hurt(damageSources().mobAttack(this),10+phase()*3);
                    ((net.minecraft.server.level.ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,ship.getX(),ship.getY()+1,ship.getZ(),40,4,.4,4,.2);
                }
            }
        }
    }
    @Override public void startSeenByPlayer(ServerPlayer player){
        super.startSeenByPlayer(player);if(teamId==null||player.getUUID()!=null&&CampaignWorldData.get(player.server).team(player)!=null
            &&CampaignWorldData.get(player.server).team(player).id.equals(teamId))boss.addPlayer(player);
    }
    @Override public void stopSeenByPlayer(ServerPlayer player){super.stopSeenByPlayer(player);boss.removePlayer(player);}
    @Override public void die(DamageSource source){
        if(!level().isClientSide&&!isDeadOrDying()&&teamId!=null)CampaignEvents.krakenDeath(this);
        super.die(source);boss.removeAllPlayers();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);if(teamId!=null)tag.putUUID("CampaignTeam",teamId);tag.putInt("CampaignAttempt",attempt);tag.putInt("CampaignPhase",phase());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);teamId=tag.hasUUID("CampaignTeam")?tag.getUUID("CampaignTeam"):null;
        attempt=tag.getInt("CampaignAttempt");phase(tag.getInt("CampaignPhase"));setNoAi(true);
    }
}

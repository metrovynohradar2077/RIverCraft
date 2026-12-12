package com.rivercraft.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Three named, persistent vanilla-based minibosses. The tag survives chunk unloads and restarts. */
@Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class FishingBosses {
    private static final String TAG="rivercraft_boss", PHASE="rivercraft_boss_phase";
    private static final Map<UUID,ServerBossEvent> BARS=new HashMap<>();
    private enum Kind {
        WATER("drowned_warden",80,6,.27,BossEvent.BossBarColor.BLUE),
        LAVA("ash_warden",110,8,.29,BossEvent.BossBarColor.RED),
        VOID("void_warden",140,9,.30,BossEvent.BossBarColor.PURPLE);
        final String id; final double hp,damage,speed; final BossEvent.BossBarColor color;
        Kind(String id,double hp,double damage,double speed,BossEvent.BossBarColor color) {
            this.id=id; this.hp=hp; this.damage=damage; this.speed=speed; this.color=color;
        }
        ItemStack trophy() { return new ItemStack(switch(this) {
            case WATER -> RiverCraft.TROPHY_WATER.get(); case LAVA -> RiverCraft.TROPHY_LAVA.get(); case VOID -> RiverCraft.TROPHY_VOID.get();
        }); }
        static Kind of(Mob mob) {
            String id=mob.getPersistentData().getString(TAG);
            for (Kind k:values()) if(k.id.equals(id)) return k;
            return null;
        }
    }
    private static void attr(Mob mob,Attribute attribute,double value) {
        var instance=mob.getAttribute(attribute); if(instance!=null) instance.setBaseValue(value);
    }
    public static boolean trySpawn(ServerPlayer p,boolean lava,boolean abyss) {
        ServerLevel level=p.serverLevel();
        Kind kind=abyss && level.dimension().equals(Level.END)?Kind.VOID:
            lava && level.dimension().equals(Level.NETHER)?Kind.LAVA:
            !lava && !abyss && level.dimension().equals(Level.OVERWORLD)?Kind.WATER:null;
        if(kind==null || level.getDifficulty()==Difficulty.PEACEFUL || !AbyssBalance.bossRoll(p.getRandom().nextDouble())) return false;
        // Do not pile bosses on top of each other. Failed placement leaves the ordinary catch intact.
        if(!level.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(48),m->m.isAlive()&&Kind.of(m)!=null).isEmpty()) return false;
        Mob mob=switch(kind) {case WATER -> RiverCraft.DROWNED_WARDEN.get().create(level); case LAVA -> RiverCraft.ASH_WARDEN.get().create(level); case VOID -> RiverCraft.VOID_WARDEN.get().create(level);}; if(mob==null) return false;
        BlockPos origin=p.blockPosition();
        boolean placed=false;
        int[] heights={0,1,-1,2,-2,3,-3,4,-4};
        search: for(int r=4;r<=10;r++) for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            for(int dy:heights) {
                BlockPos pos=origin.offset(dx,dy,dz);
                if(!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)||pos.getY()<=level.getMinBuildHeight()) continue;
                if(!level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP)) continue;
                mob.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,p.getYRot()+180,0);
                AABB box=mob.getBoundingBox();
                if(!level.noCollision(mob,box)||level.containsAnyLiquid(box)||!level.getEntities(mob,box).isEmpty()) continue;
                placed=true; break search;
            }
        }
        if(!placed) { mob.discard(); return false; }
        configure(mob,kind);
        if(!level.addFreshEntity(mob)) { mob.discard(); return false; }
        if(!p.isCreative()&&!p.isSpectator()) mob.setTarget(p);
        level.sendParticles(ParticleTypes.PORTAL,mob.getX(),mob.getY()+1,mob.getZ(),40,.7,.7,.7,.2);
        level.playSound(null,mob.blockPosition(),SoundEvents.WITHER_SPAWN,SoundSource.HOSTILE,.5F,1.2F);
        return true;
    }
    private static void configure(Mob mob,Kind kind) {
        mob.getPersistentData().putString(TAG,kind.id);
        mob.setCustomName(Component.translatable("rivercraft.boss."+kind.id)); mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        attr(mob,Attributes.MAX_HEALTH,kind.hp); attr(mob,Attributes.ATTACK_DAMAGE,kind.damage);
        attr(mob,Attributes.MOVEMENT_SPEED,kind.speed); attr(mob,Attributes.KNOCKBACK_RESISTANCE,.45);
        attr(mob,Attributes.FOLLOW_RANGE,40); attr(mob,Attributes.ARMOR,kind==Kind.WATER?3:kind==Kind.LAVA?5:4);
        mob.setHealth((float)kind.hp);
        if(kind==Kind.WATER) {
            if(mob instanceof net.minecraft.world.entity.monster.Drowned drowned) drowned.setBaby(false);
            mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.TRIDENT)); mob.setDropChance(EquipmentSlot.MAINHAND,0);
        } else if(kind==Kind.LAVA) {
            mob.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STONE_SWORD)); mob.setDropChance(EquipmentSlot.MAINHAND,0);
        }
    }
    @SubscribeEvent public static void join(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if(event.getLevel().isClientSide || !(event.getEntity() instanceof Mob mob) || Kind.of(mob)!=null) return;
        Kind kind=mob.getType()==RiverCraft.DROWNED_WARDEN.get()?Kind.WATER:mob.getType()==RiverCraft.ASH_WARDEN.get()?Kind.LAVA:mob.getType()==RiverCraft.VOID_WARDEN.get()?Kind.VOID:null;
        if(kind!=null) configure(mob,kind);
    }
    @SubscribeEvent public static void tick(LivingEvent.LivingTickEvent event) {
        if(!(event.getEntity() instanceof Mob mob)||!(mob.level() instanceof ServerLevel level)) return;
        Kind kind=Kind.of(mob); if(kind==null) return;
        if(!mob.isAlive()) { remove(mob.getUUID()); return; }
        float ratio=mob.getHealth()/mob.getMaxHealth();
        if(ratio<=.5F&&!mob.getPersistentData().getBoolean(PHASE)) {
            mob.getPersistentData().putBoolean(PHASE,true);
            attr(mob,Attributes.MOVEMENT_SPEED,kind.speed*1.18); attr(mob,Attributes.ATTACK_DAMAGE,kind.damage*1.2);
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,100,0));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,mob.getX(),mob.getY()+1,mob.getZ(),30,.5,.8,.5,.05);
            level.playSound(null,mob.blockPosition(),SoundEvents.WITHER_HURT,SoundSource.HOSTILE,.8F,.8F);
        }
        ServerBossEvent bar=BARS.computeIfAbsent(mob.getUUID(),id->new ServerBossEvent(mob.getDisplayName(),kind.color,BossEvent.BossBarOverlay.NOTCHED_10));
        bar.setProgress(Math.max(0,Math.min(1,ratio)));
        bar.setName(Component.translatable("rivercraft.bossbar."+kind.id,(int)Math.ceil(mob.getHealth()),(int)mob.getMaxHealth(),mob.getPersistentData().getBoolean(PHASE)?2:1));
        // A visible wind-up precedes the drowned warden's wave. No block damage.
        if(kind==Kind.WATER) {
            if(mob.tickCount%20==0 && (mob.getTarget()==null||!mob.getTarget().isAlive())) {
                var nearest=level.getNearestPlayer(mob,32);
                if(nearest!=null&&!nearest.isCreative()&&!nearest.isSpectator()) mob.setTarget(nearest);
            }
            int period=mob.getPersistentData().getBoolean(PHASE)?100:140;
            int cycle=mob.tickCount%period;
            if(cycle>=period-25 && cycle%5==0) {
                for(int i=0;i<24;i++) {
                    double angle=i*Math.PI/12;
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,mob.getX()+4*Math.cos(angle),mob.getY()+.15,mob.getZ()+4*Math.sin(angle),1,0,0,0,0);
                }
                if(cycle==period-25) level.playSound(null,mob.blockPosition(),SoundEvents.CONDUIT_AMBIENT,SoundSource.HOSTILE,.8F,.7F);
            }
            if(cycle==0 && mob.tickCount>0) {
                for(ServerPlayer target:level.players()) if(!target.isCreative()&&!target.isSpectator()&&target.distanceToSqr(mob)<=16&&mob.hasLineOfSight(target)) {
                    target.hurt(level.damageSources().mobAttack(mob),mob.getPersistentData().getBoolean(PHASE)?6:4);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50,0));
                }
                level.sendParticles(ParticleTypes.SPLASH,mob.getX(),mob.getY()+.5,mob.getZ(),40,2,.3,2,.1);
                level.playSound(null,mob.blockPosition(),SoundEvents.GENERIC_SPLASH,SoundSource.HOSTILE,.9F,.7F);
            }
        }
        if(mob.tickCount%10==0) {
            for(ServerPlayer viewer:level.players()) {
                if(viewer.distanceToSqr(mob)<=48*48) bar.addPlayer(viewer); else bar.removePlayer(viewer);
            }
            for(ServerPlayer viewer:java.util.List.copyOf(bar.getPlayers())) if(viewer.level()!=level||!level.players().contains(viewer)) bar.removePlayer(viewer);
        }
    }
    @SubscribeEvent public static void hit(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || !(event.getSource().getEntity() instanceof Mob mob)) return;
        Kind kind=Kind.of(mob); if(kind==null) return;
        if (kind==Kind.WATER) player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,0));
        else if (kind==Kind.LAVA) player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,60,0));
        else player.addEffect(new MobEffectInstance(MobEffects.DARKNESS,60,0));
    }
    @SubscribeEvent public static void drops(LivingDropsEvent event) {
        if(!(event.getEntity() instanceof Mob mob)) return;
        Kind kind=Kind.of(mob); if(kind==null) return;
        remove(mob.getUUID());
        if(event.getSource().getEntity() instanceof Player || mob.getKillCredit() instanceof Player) {
            event.getDrops().add(new ItemEntity(mob.level(),mob.getX(),mob.getY()+.4,mob.getZ(),kind.trophy()));
        }
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) { if(!event.getLevel().isClientSide) remove(event.getEntity().getUUID()); }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) { for(var bar:BARS.values()) bar.removeAllPlayers(); BARS.clear(); }
    private static void remove(UUID id) { var bar=BARS.remove(id); if(bar!=null) bar.removeAllPlayers(); }
}

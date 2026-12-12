package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

final class ShipKit extends Item {
    private final int tier;
    record Launch(Vec3 position,float yaw,String problem){}

    ShipKit(int tier){
        super(new Properties().stacksTo(1));
        this.tier=tier;
    }
    int tier(){return tier;}

    static boolean packed(ItemStack stack){
        return stack.getItem() instanceof ShipKit && stack.hasTag() && stack.getTag().hasUUID(ShipPacking.KEY);
    }

    @Override public InteractionResult useOn(UseOnContext ctx){
        var player=ctx.getPlayer();
        return player==null?InteractionResult.PASS:place(ctx.getLevel(),player,ctx.getItemInHand());
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        return new InteractionResultHolder<>(place(level,player,stack),stack);
    }

    private InteractionResult place(Level level,Player player,ItemStack stack){
        if(level.isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer server))return InteractionResult.FAIL;
        if(!OceanMaterials.ocean(level)){Ships.oceanRequired(player);return InteractionResult.FAIL;}
        return deploy(server,stack,target(player),player.getYRot());
    }

    static BlockHitResult target(Player player){
        return ShipWaterTarget.find(player.level(),player.getEyePosition(),player.getLookAngle(),player.getBlockReach(),
            CollisionContext.of(player),ShipKit::water);
    }
    private static boolean water(FluidState fluid){
        return fluid.is(FluidTags.WATER) || fluid.getType()==ForgottenOcean.WATER.get()
            || fluid.getType()==ForgottenOcean.FLOW.get();
    }

    void launchClick(ServerPlayer player,ItemStack stack,BlockPos surface,double x,double z,float yaw){
        var level=player.serverLevel();
        if(!OceanMaterials.ocean(level)){Ships.oceanRequired(player);return;}
        if(!player.isAlive() || player.isSpectator() || !Float.isFinite(yaw))return;
        BlockHitResult hit=null;
        if(surface!=null && !level.isOutsideBuildHeight(surface) && level.hasChunkAt(surface)
            && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(surface))<=Math.pow(player.getBlockReach()+1.25,2))
            hit=ShipWaterTarget.validate(level,player.getEyePosition(),surface,x,z,player.getBlockReach()+.25,
                CollisionContext.of(player),ShipKit::water);
        deploy(player,stack,hit,surface==null?player.getYRot():net.minecraft.util.Mth.wrapDegrees(yaw));
    }

    private InteractionResult deploy(ServerPlayer player,ItemStack stack,BlockHitResult hit,float yaw){
        var level=player.serverLevel();
        var ship=prototype(level);
        if(ship==null)return reject(player,"place_spawn");
        boolean packed=packed(stack);
        var berth=plan(player,stack,ship,hit,yaw);
        if(berth.problem()!=null)return reject(player,berth.problem());
        var registry=packed?ShipPacking.get(player):null;
        var key=packed?stack.getTag().getUUID(ShipPacking.KEY):null;
        var data=packed?registry.take(key):null;
        if(packed && data==null)return reject(player,"pack_used");
        boolean placed=false;
        try {
            if(data!=null){
                if(data.getInt("Tier")!=tier)return reject(player,"place_invalid");
                ship.readAdditionalSaveData(data);
                ShipRespawn.ensureUniqueId(ship);
                if(data.contains("CustomName",8))ship.setCustomName(Component.Serializer.fromJson(data.getString("CustomName")));
            }else ship.owner=player.getUUID();
            ship.setYRot(berth.yaw());
            ship.setPos(berth.position());
            ship.setOldPosAndRot();
            ship.rebaseAnchor();
            placed=level.addFreshEntity(ship);
            if(!placed)return reject(player,"place_spawn");
            CampaignEvents.shipLaunched(player,ship);
            if(packed || !player.isCreative())stack.shrink(1);
            return InteractionResult.CONSUME;
        } finally {
            if(!placed && data!=null)registry.put(key,data);
        }
    }

    FishingShip prototype(Level level){
        var ship=Ships.TYPE.get().create(level);
        if(ship!=null)while(ship.tier()<tier)ship.upgrade();
        return ship;
    }

    Launch plan(Player player,ItemStack stack,FishingShip ship,BlockHitResult hit,float yaw){
        var level=player.level();
        var fallback=hit==null?player.getEyePosition().add(player.getLookAngle().scale(4)):hit.getLocation();
        if(!OceanMaterials.ocean(level))return new Launch(fallback,yaw,"ocean_only");
        if(hit==null)return new Launch(fallback,yaw,"place_target");
        if(tier>1 && !packed(stack) && player instanceof ServerPlayer server && !CampaignEvents.canDeploy(server,tier))return new Launch(fallback,yaw,tier==4?"need_victory":"place_invalid");
        ship.setYRot(yaw);
        var clicked=hit.getBlockPos();
        if(!level.mayInteract(player,clicked) || !player.mayUseItemAt(clicked,hit.getDirection(),stack))
            return new Launch(fallback,yaw,"place_denied");
        var aim=hit.getLocation();
        var direction=Vec3.directionFromRotation(0,ship.getYRot());
        var center=Vec3.atCenterOf(clicked);
        double halfLength=ShipDeck.plan(ship.tier()).halfLength();
        // A large ship usually cannot be centered within click range of the player.
        var candidates=List.of(aim,center,aim.add(direction.scale(halfLength*.65)),aim.add(direction.scale(halfLength-.40)));
        Launch rejected=null;
        for(var candidate:candidates){
            var base=BlockPos.containing(candidate.x,clicked.getY(),candidate.z);
            double y=Double.NaN;
            for(int dy:new int[]{0,1,-1}){
                var cell=base.offset(0,dy,0);
                if(!level.hasChunkAt(cell))continue;
                y=ShipWaterTarget.surface(level,cell,ShipKit::water);
                if(Double.isFinite(y)){base=cell;break;}
            }
            if(!Double.isFinite(y))continue;
            ship.prepareLaunch(candidate.x,y,candidate.z);
            String failure=!level.mayInteract(player,base) || !player.mayUseItemAt(base,hit.getDirection(),stack)
                ?"place_denied":obstruction(level,ship);
            var plan=new Launch(ship.position(),yaw,failure);
            if(failure==null)return plan;
            if(rejected==null)rejected=plan;
        }
        return rejected==null?new Launch(fallback,yaw,"place_target"):rejected;
    }

    private static String obstruction(Level level,FishingShip ship){
        var hull=ship.getBoundingBox();
        var border=level.getWorldBorder();
        if(hull.minX<border.getMinX() || hull.maxX>border.getMaxX()
            || hull.minZ<border.getMinZ() || hull.maxZ>border.getMaxZ())return "place_border";
        if(ShipCollision.hullOccupied(ship,hull,null))return "place_ship";
        var pose=ship.deckPose();
        double length=ShipDeck.plan(ship.tier()).halfLength();
        for(double fraction:new double[]{-.84,-.4,0,.4,.84}){
            var point=pose.world(new Vec3(0,-.21,length*fraction));
            var keel=BlockPos.containing(point);
            if(!level.hasChunkAt(keel))return "place_depth";
            var fluid=level.getFluidState(keel);
            if(!water(fluid) || point.y>keel.getY()+fluid.getHeight(level,keel)+.001)return "place_depth";
        }
        if(!ShipCollision.terrainClear(ship,pose))return "place_blocks";
        if(!level.getEntities(ship,hull,e->!(e instanceof FishingShip) && !e.isSpectator()
                && (e.isPickable()||e.canBeCollidedWith()) && ShipCollision.withinHull(ship,e.getBoundingBox())).isEmpty())
            return "place_entity";
        return null;
    }

    private static InteractionResult reject(ServerPlayer player,String reason){
        player.displayClientMessage(Ships.msg(reason),true);
        return InteractionResult.FAIL;
    }

    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){
        lines.add(Ships.msg("kit_tier",tier,Ships.msg("tier"+tier)).copy().withStyle(ChatFormatting.GOLD));
        lines.add(Ships.msg("kit_hold",packed(stack)?stack.getTag().getInt("CargoUsed"):0,
            switch(tier){case 2->27;case 3,4->54;default->9;}).copy().withStyle(ChatFormatting.GRAY));
    }
}

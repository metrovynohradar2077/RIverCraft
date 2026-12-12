package com.rivercraft.fishing;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.level.material.FluidState;

/** Finds an exposed water surface, independent of the fluid's cached raycast volume. */
final class ShipWaterTarget {
    private static final double SURFACE_AIM_ASSIST = 2.5;
    private static final double EDGE = .001;

    private ShipWaterTarget() {}

    static BlockHitResult find(BlockGetter world, Vec3 eye, Vec3 view, double reach,
                               CollisionContext context, Predicate<FluidState> navigable){
        if(reach<=0 || view.lengthSqr()<1e-8)return null;
        var look=view.normalize();
        var end=eye.add(look.scale(reach));
        var target=BlockGetter.traverseBlocks(eye,end,world,(level,pos)->{
            double height=surface(level,pos,navigable);
            if(!Double.isFinite(height) || Math.abs(look.y)<1e-8)return null;
            double distance=(height-eye.y)/look.y;
            if(distance<0 || distance>reach)return null;
            var point=eye.add(look.scale(distance));
            if(point.x<pos.getX()-EDGE || point.x>pos.getX()+1+EDGE
                || point.z<pos.getZ()-EDGE || point.z>pos.getZ()+1+EDGE)return null;
            return hit(level,eye,pos,point,context);
        },level->null);
        if(target!=null)return target;

        // A nearly horizontal shore or swimming view can cross a water column
        // without crossing its top. Try visible tops along the aimed direction.
        if(look.horizontalDistance()<.45 || look.y>.35)return null;
        var direction=new Vec3(look.x,0,look.z).normalize();
        boolean wet=navigable.test(world.getFluidState(BlockPos.containing(eye)));
        for(double distance=Math.floor(reach*2)/2;distance>=.5;distance-=.5){
            var point=eye.add(direction.scale(distance));
            int middle=BlockPos.containing(point).getY();
            for(int offset=0;offset<=3;offset++){
                for(int dy:offset==0?new int[]{0}:new int[]{-offset,offset}){
                    var pos=BlockPos.containing(point.x,middle+dy,point.z);
                    double height=surface(world,pos,navigable);
                    if(!Double.isFinite(height) || Math.abs(height-eye.y)>SURFACE_AIM_ASSIST
                        || !wet && height>eye.y+EDGE)continue;
                    var candidate=new Vec3(point.x,height,point.z);
                    if(candidate.distanceToSqr(eye)>reach*reach)continue;
                    target=hit(world,eye,pos,candidate,context);
                    if(target!=null)return target;
                }
            }
        }
        return null;
    }

    static double surface(BlockGetter world,BlockPos pos,Predicate<FluidState> navigable){
        var fluid=world.getFluidState(pos);
        if(fluid.isEmpty() || !navigable.test(fluid) || !world.getFluidState(pos.above()).isEmpty()
            || !world.getBlockState(pos).getCollisionShape(world,pos).isEmpty())return Double.NaN;
        return pos.getY()+fluid.getHeight(world,pos);
    }

    static BlockHitResult validate(BlockGetter world,Vec3 eye,BlockPos pos,double x,double z,double reach,
                                   CollisionContext context,Predicate<FluidState> navigable){
        if(!Double.isFinite(x)||!Double.isFinite(z) || x<pos.getX() || x>=pos.getX()+1
            || z<pos.getZ() || z>=pos.getZ()+1)return null;
        double height=surface(world,pos,navigable);
        if(!Double.isFinite(height))return null;
        var point=new Vec3(x,height,z);
        return point.distanceToSqr(eye)<=reach*reach?hit(world,eye,pos,point,context):null;
    }

    private static BlockHitResult hit(BlockGetter world,Vec3 eye,BlockPos pos,Vec3 point,CollisionContext context){
        if(point.distanceToSqr(eye)<1e-6)return null;
        var obstruction=BlockGetter.traverseBlocks(eye,point,world,(level,cell)->
            level.getBlockState(cell).getCollisionShape(level,cell,context).clip(eye,point,cell),level->null);
        if(obstruction!=null)return null;
        return new BlockHitResult(new Vec3(
            Math.max(pos.getX()+EDGE,Math.min(pos.getX()+1-EDGE,point.x)),point.y,
            Math.max(pos.getZ()+EDGE,Math.min(pos.getZ()+1-EDGE,point.z))),Direction.UP,pos.immutable(),false);
    }
}

package com.rivercraft.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;

/** An in-memory block view. No registered world, server or client is started. */
public final class ShipWaterTargetTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        // Bootstrap only built-in data on the standalone classpath. Forge's full
        // Bootstrap also starts transformed networking, which this test does not use.
        var bootstrapped=Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        net.minecraftforge.registries.GameData.unfreezeData();
        var type=new FluidType(FluidType.Properties.create().supportsBoating(true));
        ForgeFlowingFluid[] astral=new ForgeFlowingFluid[2];
        var properties=new ForgeFlowingFluid.Properties(()->type,()->astral[0],()->astral[1]);
        astral[0]=new ForgeFlowingFluid.Source(properties);
        astral[1]=new ForgeFlowingFluid.Flowing(properties);
        var source=astral[0].defaultFluidState();
        var flowing=astral[1].getFlowing(4,false);
        Predicate<FluidState> water=s->s.getType()==astral[0] || s.getType()==astral[1];
        var world=new WaterView();
        for(int z=0;z<=6;z++){
            world.fluids.put(new BlockPos(0,0,z),source);
            world.fluids.put(new BlockPos(0,-1,z),source);
        }
        var shore=new Vec3(.5,2.12,-.5);
        var direct=aim(world,shore,new Vec3(0,-.4,1),4.5,water);
        check(direct!=null && direct.getBlockPos().getY()==0,"direct ray from shore");
        var shallow=aim(world,shore,new Vec3(0,-.07,1),4.5,water);
        check(shallow!=null,"shallow shore click");
        check(shallow.getLocation().distanceTo(shore)<=4.5,"shore reach");
        check(ShipWaterTarget.validate(world,shore,shallow.getBlockPos(),shallow.getLocation().x,
            shallow.getLocation().z,4.5,CollisionContext.empty(),water)!=null,"server validates the preview point");
        var swimmer=new Vec3(.5,-.25,.5);
        var fromWater=aim(world,swimmer,new Vec3(0,0,1),4.5,water);
        check(fromWater!=null && fromWater.getBlockPos().getY()==0,"submerged ray must resolve the exposed top");
        check(world.getFluidState(fromWater.getBlockPos().above()).isEmpty(),"normalized surface");

        var flowingPool=new WaterView();
        var cell=new BlockPos(0,0,1);
        flowingPool.fluids.put(cell,flowing);
        var drip=aim(flowingPool,shore,new Vec3(0,-.8,1),4.5,water);
        check(drip!=null && drip.getBlockPos().equals(cell),"flowing astral water");
        check(Math.abs(drip.getLocation().y-flowing.getHeight(flowingPool,cell))<1e-6,"actual fluid height");
        check(aim(world,shore,new Vec3(0,-.07,1),1,water)==null,"cannot spawn beyond reach");
        var wall=new WaterView();
        wall.fluids.putAll(world.fluids);
        for(int y=-1;y<=2;y++)wall.blocks.put(new BlockPos(0,y,0),Blocks.STONE.defaultBlockState());
        check(aim(wall,shore,new Vec3(0,-.07,1),4.5,water)==null,"dry wall blocks the ray and assist");
        check(ShipWaterTarget.validate(wall,shore,shallow.getBlockPos(),shallow.getLocation().x,
            shallow.getLocation().z,4.5,CollisionContext.empty(),water)==null,"server rejects stale preview through a wall");
        check(aim(world,shore,new Vec3(0,-.07,-1),4.5,water)==null,"must look towards the water");
        System.out.println("Forge astral source and flow: first surface from shore or underwater, wall and reach limits OK");
    }

    private static BlockHitResult aim(WaterView world,Vec3 eye,Vec3 direction,double reach,Predicate<FluidState> water){
        return ShipWaterTarget.find(world,eye,direction,reach,CollisionContext.empty(),water);
    }

    private static void check(boolean condition,String label){
        if(!condition)throw new AssertionError(label);
    }

    private static final class WaterView implements BlockGetter {
        final Map<BlockPos,FluidState> fluids=new HashMap<>();
        final Map<BlockPos,BlockState> blocks=new HashMap<>();
        @Override public BlockEntity getBlockEntity(BlockPos pos){return null;}
        @Override public BlockState getBlockState(BlockPos pos){return blocks.getOrDefault(pos,Blocks.AIR.defaultBlockState());}
        @Override public FluidState getFluidState(BlockPos pos){return fluids.getOrDefault(pos,Fluids.EMPTY.defaultFluidState());}
        @Override public int getHeight(){return 256;}
        @Override public int getMinBuildHeight(){return -64;}
    }
}

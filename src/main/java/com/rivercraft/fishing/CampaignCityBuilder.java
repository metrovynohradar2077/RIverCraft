package com.rivercraft.fishing;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Organic medieval city: irregular burgage plots, timber-framed houses and lived-in interiors. */
final class CampaignCityBuilder {
    private static final Block QUARTZ=OceanMaterials.material("astral_quartz");
    private static final Block MARBLE=OceanMaterials.material("royal_marble");
    private static final Block SLATE=OceanMaterials.material("tideworn_slate");
    private static final Block GLASS=OceanMaterials.material("abyssal_glass");
    private record Spec(int x,int z,int hw,int hd,int floors,Direction facing,int style){}
    private static final List<Spec> HOUSES=List.of(
        new Spec(-52,-13,2,3,2,Direction.SOUTH,0),new Spec(-42,-18,3,3,3,Direction.SOUTH,1),
        new Spec(-26,-16,2,4,2,Direction.SOUTH,2),new Spec(-12,-20,3,3,2,Direction.SOUTH,3),
        new Spec(8,-13,2,3,3,Direction.SOUTH,4),new Spec(14,-24,3,4,2,Direction.SOUTH,0),
        new Spec(25,-14,2,3,2,Direction.SOUTH,1),new Spec(48,-18,3,3,3,Direction.SOUTH,2),
        new Spec(-48,15,3,3,2,Direction.NORTH,3),new Spec(-39,21,2,4,3,Direction.NORTH,4),
        new Spec(-21,13,2,3,2,Direction.NORTH,0),new Spec(-6,22,3,3,2,Direction.NORTH,1),
        new Spec(10,14,2,4,3,Direction.NORTH,2),new Spec(24,23,3,3,2,Direction.NORTH,3),
        new Spec(43,13,2,3,2,Direction.NORTH,4),new Spec(52,19,3,4,3,Direction.NORTH,0),
        new Spec(-56,35,2,3,2,Direction.NORTH,1),new Spec(-40,40,3,3,2,Direction.NORTH,2),
        new Spec(-22,38,2,4,3,Direction.NORTH,3),new Spec(7,43,3,3,2,Direction.NORTH,4),
        new Spec(16,40,2,3,2,Direction.NORTH,0),new Spec(25,38,3,4,3,Direction.NORTH,1),
        new Spec(54,36,2,3,2,Direction.NORTH,2),new Spec(-56,-36,3,3,2,Direction.SOUTH,3),
        new Spec(-38,-43,2,4,3,Direction.SOUTH,4),new Spec(-19,-36,3,3,2,Direction.SOUTH,0),
        new Spec(10,-44,2,3,2,Direction.SOUTH,1),new Spec(20,-38,3,4,3,Direction.SOUTH,2),
        new Spec(43,-43,2,3,2,Direction.SOUTH,3),new Spec(57,-34,2,3,2,Direction.WEST,4));
    private CampaignCityBuilder(){}

    static void build(ServerLevel level,CampaignWorldData.Team team,int cx,int ground,int cz){
        streets(level,cx,ground,cz);plaza(level,cx,ground,cz);
        int index=0;
        for(Spec spec:HOUSES){
            BlockPos base=new BlockPos(cx+spec.x,ground+1,cz+spec.z);
            house(level,base,spec,index);resident(level,team,index,local(base,spec.facing,0,1,Math.max(0,spec.hd-2)));index++;
        }
        gardens(level,cx,ground,cz);dock(level,cx,ground,cz);
    }

    /** Repairs the 7.4.2 ground-floor lantern without replacing player edits. */
    static void polishInteriors(ServerLevel level,int cx,int ground,int cz){
        BlockState hanging=Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);
        for(Spec spec:HOUSES){
            BlockPos base=new BlockPos(cx+spec.x,ground+1,cz+spec.z);
            BlockPos floor=local(base,spec.facing,0,3,0),lamp=local(base,spec.facing,0,2,0);
            if(level.getBlockState(floor).equals(hanging)&&level.isEmptyBlock(lamp)){
                level.setBlock(lamp,hanging,3);
                level.setBlock(floor,OceanMaterials.PLANKS.get().defaultBlockState(),3);
            }
        }
    }

    private static void streets(ServerLevel level,int cx,int ground,int cz){
        for(int x=-63;x<=63;x++){
            int center=(int)Math.round(Math.sin(x*.075)*5);
            for(int dz=-3;dz<=3;dz++)paving(level,new BlockPos(cx+x,ground,cz+center+dz),x,dz);
        }
        for(int lane:new int[]{-31,1,34})for(int z=-51;z<=51;z++){
            int center=lane+(int)Math.round(Math.sin(z*.09)*3);
            for(int dx=-2;dx<=2;dx++)paving(level,new BlockPos(cx+center+dx,ground,cz+z),center+dx,z);
        }
        for(int x=-15;x<=15;x++)for(int z=-15;z<=15;z++)if(x*x+z*z<=15*15)
            paving(level,new BlockPos(cx+x,ground,cz+z),x,z);
        for(int angle=0;angle<360;angle+=2)for(int width=-1;width<=1;width++){
            double a=Math.toRadians(angle);int x=(int)Math.round((50+width)*Math.cos(a)),z=(int)Math.round((48+width)*Math.sin(a));
            paving(level,new BlockPos(cx+x,ground,cz+z),x,z);
        }
        for(int x:new int[]{-49,-25,2,28,52}){
            int z=(int)Math.round(Math.sin(x*.075)*5)+(x%2==0?5:-5);
            for(int y=1;y<=2;y++)level.setBlock(new BlockPos(cx+x,ground+y,cz+z),Blocks.DARK_OAK_FENCE.defaultBlockState(),3);
            level.setBlock(new BlockPos(cx+x,ground+3,cz+z),Blocks.LANTERN.defaultBlockState(),3);
        }
    }
    private static void paving(ServerLevel level,BlockPos pos,int x,int z){
        if(nearHouse(x,z))return;
        int variant=Math.floorMod(x*31+z*17,11);
        level.setBlock(pos,variant<7?SLATE.defaultBlockState():variant<10?OceanMaterials.SLATE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP):MARBLE.defaultBlockState(),3);
    }

    private static boolean nearHouse(int x,int z){
        for(Spec spec:HOUSES){
            boolean turned=spec.facing==Direction.EAST||spec.facing==Direction.WEST;
            int rx=(turned?spec.hd:spec.hw)+3,rz=(turned?spec.hw:spec.hd)+3;
            if(Math.abs(x-spec.x)<=rx&&Math.abs(z-spec.z)<=rz)return true;
        }
        return false;
    }

    private static void house(ServerLevel level,BlockPos base,Spec spec,int index){
        int hw=spec.hw,hd=spec.hd,floors=spec.floors;Direction facing=spec.facing;
        for(int x=-hw;x<=hw;x++)for(int z=-hd;z<=hd;z++){
            put(level,base,facing,x,0,z,OceanMaterials.PLANKS.get().defaultBlockState());
            if(Math.abs(x)==hw||Math.abs(z)==hd)put(level,base,facing,x,1,z,MARBLE.defaultBlockState());
        }
        for(int story=0;story<floors;story++){
            int ex=story==0?hw:hw+1,ed=story==0?hd:hd+1,baseY=1+story*3;
            if(story>0)for(int x=-ex;x<=ex;x++)for(int z=-ed;z<=ed;z++)if(!ladderHole(spec,x,z))
                put(level,base,facing,x,baseY-1,z,OceanMaterials.PLANKS.get().defaultBlockState());
            for(int y=baseY;y<baseY+3;y++)for(int x=-ex;x<=ex;x++)for(int z=-ed;z<=ed;z++){
                if(Math.abs(x)!=ex&&Math.abs(z)!=ed||story==0&&z==ed&&x==0&&y<=2)continue;
                boolean corner=Math.abs(x)==ex&&Math.abs(z)==ed;
                boolean window=y==baseY+1&&!corner&&((Math.abs(z)==ed&&Math.abs(x)==1)||(Math.abs(x)==ex&&Math.abs(z)==1));
                BlockState state;
                if(corner)state=OceanMaterials.LOG.get().defaultBlockState();
                else if(window)state=GLASS.defaultBlockState();
                else if(y==baseY+2)state=log(Math.abs(z)==ed?Direction.Axis.X:Direction.Axis.Z);
                else state=story==0?(index%3==0?MARBLE.defaultBlockState():QUARTZ.defaultBlockState()):QUARTZ.defaultBlockState();
                put(level,base,facing,x,y,z,state);
            }
            // Slender facade posts and small window ledges preserve the restrained medieval silhouette.
            for(int x:new int[]{-ex,ex})for(int y=baseY;y<baseY+3;y++)
                put(level,base,facing,x,y,ed,OceanMaterials.LOG.get().defaultBlockState());
            if(story>0){
                put(level,base,facing,-1,baseY,ed+1,OceanMaterials.ASTRAL_SLAB.get().defaultBlockState());
                put(level,base,facing,1,baseY,ed+1,OceanMaterials.ASTRAL_SLAB.get().defaultBlockState());
                if(index%2==0)put(level,base,facing,-1,baseY+1,ed+1,OceanMaterials.REED.get().defaultBlockState());
            }
        }
        // Clear both blocks even when replacing a structure from an older city layout.
        put(level,base,facing,0,1,hd,Blocks.AIR.defaultBlockState());
        put(level,base,facing,0,2,hd,Blocks.AIR.defaultBlockState());
        roof(level,base,spec);
        interior(level,base,spec,index);
    }

    private static void roof(ServerLevel level,BlockPos base,Spec spec){
        int roofY=1+spec.floors*3,roofHw=spec.hw+2,roofHd=spec.hd+2;
        for(int step=0;step<=roofHw;step++){
            int x=roofHw-step,y=roofY+step;
            for(int z=-roofHd;z<=roofHd;z++){
                put(level,base,spec.facing,-x,y,z,OceanMaterials.SLATE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING,Direction.WEST));
                put(level,base,spec.facing,x,y,z,OceanMaterials.SLATE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING,Direction.EAST));
            }
            for(int gx=-x+1;gx<x;gx++)for(int z:new int[]{-roofHd,roofHd}){
                BlockState state=gx==0?log(Direction.Axis.Y):QUARTZ.defaultBlockState();
                if(step==1&&gx==0&&z==roofHd)state=GLASS.defaultBlockState();
                put(level,base,spec.facing,gx,y,z,state);
            }
            if(x==0)for(int z=-roofHd;z<=roofHd;z++)
                put(level,base,spec.facing,0,y,z,OceanMaterials.SLATE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        }
        for(int y=roofY;y<=roofY+roofHw+2;y++)
            put(level,base,spec.facing,-spec.hw+1,y,-spec.hd+1,MARBLE.defaultBlockState());
        if(spec.style%2==0){
            put(level,base,spec.facing,0,roofY+1,roofHd+1,OceanMaterials.ASTRAL_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
            put(level,base,spec.facing,0,roofY+2,roofHd,GLASS.defaultBlockState());
        }
    }

    private static void interior(ServerLevel level,BlockPos base,Spec spec,int index){
        Direction facing=spec.facing;
        put(level,base,facing,-1,1,-1,Blocks.CAMPFIRE.defaultBlockState());
        put(level,base,facing,-2,1,-1,MARBLE.defaultBlockState());
        put(level,base,facing,1,1,0,OceanMaterials.ASTRAL_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        put(level,base,facing,2,1,0,OceanMaterials.ASTRAL_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING,Direction.WEST));
        put(level,base,facing,0,1,Math.min(1,spec.hd-1),index%2==0?Blocks.BLUE_CARPET.defaultBlockState():Blocks.RED_CARPET.defaultBlockState());
        Block workshop=switch(spec.style){case 0->Blocks.BARREL;case 1->Blocks.SMOKER;case 2->Blocks.LOOM;case 3->Blocks.STONECUTTER;default->Blocks.CARTOGRAPHY_TABLE;};
        put(level,base,facing,-spec.hw+1,1,spec.hd-1,workshop.defaultBlockState());
        put(level,base,facing,spec.hw-1,1,spec.hd-1,Blocks.CHEST.defaultBlockState());
        if(spec.style==4)put(level,base,facing,-spec.hw+1,2,spec.hd-1,Blocks.BOOKSHELF.defaultBlockState());
        if(spec.style==0)put(level,base,facing,-spec.hw+1,1,0,Blocks.CAULDRON.defaultBlockState());
        if(spec.style==2)put(level,base,facing,spec.hw-1,1,0,Blocks.COMPOSTER.defaultBlockState());
        put(level,base,facing,0,2,0,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        int ladderX=spec.hw-1,ladderZ=-spec.hd+1,top=1+(spec.floors-1)*3;
        for(int y=1;y<=top+1;y++)put(level,base,facing,ladderX,y,ladderZ,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.SOUTH));
        int bedroom=1+(spec.floors-1)*3;
        BlockState bed=Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
        put(level,base,facing,-1,bedroom,0,bed.setValue(BedBlock.PART,BedPart.FOOT));
        put(level,base,facing,-1,bedroom,1,bed.setValue(BedBlock.PART,BedPart.HEAD));
        put(level,base,facing,0,bedroom,0,index%2==0?Blocks.RED_CARPET.defaultBlockState():Blocks.BLUE_CARPET.defaultBlockState());
        put(level,base,facing,1,bedroom,-1,spec.style==4?Blocks.BOOKSHELF.defaultBlockState():Blocks.BARREL.defaultBlockState());
        put(level,base,facing,0,bedroom+2,0,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        put(level,base,facing,-2,bedroom,1,Blocks.FLOWER_POT.defaultBlockState());
    }

    private static boolean ladderHole(Spec spec,int x,int z){return x==spec.hw-1&&z==-spec.hd+1;}
    private static BlockState log(Direction.Axis axis){return OceanMaterials.LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis);}

    private static void plaza(ServerLevel level,int cx,int ground,int cz){
        BlockPos center=new BlockPos(cx,ground+1,cz);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)if(Math.abs(x)==2||Math.abs(z)==2)
            level.setBlock(center.offset(x,0,z),MARBLE.defaultBlockState(),3);
        level.setBlock(center,Blocks.WATER.defaultBlockState(),3);
        for(int x:new int[]{-2,2})for(int z:new int[]{-2,2}){
            for(int y=1;y<=3;y++)level.setBlock(center.offset(x,y,z),OceanMaterials.LOG.get().defaultBlockState(),3);
            level.setBlock(center.offset(x,4,z),OceanMaterials.SLATE_SLAB.get().defaultBlockState(),3);
        }
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)level.setBlock(center.offset(x,4,z),OceanMaterials.SLATE_SLAB.get().defaultBlockState(),3);
        for(int i=0;i<4;i++){
            int x=i<2?-10:10,z=i%2==0?-7:7;
            for(int dx=-2;dx<=2;dx++)level.setBlock(new BlockPos(cx+x+dx,ground+3,cz+z),i%2==0?Blocks.BLUE_WOOL.defaultBlockState():Blocks.RED_WOOL.defaultBlockState(),3);
            for(int dx:new int[]{-2,2})for(int y=1;y<=2;y++)level.setBlock(new BlockPos(cx+x+dx,ground+y,cz+z),OceanMaterials.LOG.get().defaultBlockState(),3);
            level.setBlock(new BlockPos(cx+x,ground+1,cz+z),Blocks.BARREL.defaultBlockState(),3);
        }
    }

    private static void gardens(ServerLevel level,int cx,int ground,int cz){
        int[][] trees={{-62,24},{62,24},{-61,-24},{61,-22},{-28,52},{28,-52},{8,53},{-7,-54}};
        for(int[] tree:trees){
            for(int y=1;y<=4;y++)level.setBlock(new BlockPos(cx+tree[0],ground+y,cz+tree[1]),OceanMaterials.LOG.get().defaultBlockState(),3);
            for(int x=-2;x<=2;x++)for(int y=3;y<=5;y++)for(int z=-2;z<=2;z++)if(Math.abs(x)+Math.abs(z)+Math.abs(y-4)<=3)
                level.setBlock(new BlockPos(cx+tree[0]+x,ground+y,cz+tree[1]+z),OceanMaterials.LEAVES.get().defaultBlockState(),3);
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)if((x+z)%2==0)
                level.setBlock(new BlockPos(cx+tree[0]+x,ground+1,cz+tree[1]+z),OceanMaterials.REED.get().defaultBlockState(),3);
        }
    }
    private static void dock(ServerLevel level,int cx,int ground,int cz){
        int z=(int)Math.round(Math.sin(-62*.075)*5);
        for(int x=-78;x<=-62;x++)for(int dz=-2;dz<=2;dz++){
            level.setBlock(new BlockPos(cx+x,ground+1,cz+z+dz),OceanMaterials.PLANKS.get().defaultBlockState(),3);
            if((x+78)%5==0&&Math.abs(dz)==2)for(int y=ground-3;y<=ground+2;y++)
                level.setBlock(new BlockPos(cx+x,y,cz+z+dz),OceanMaterials.LOG.get().defaultBlockState(),3);
        }
    }

    private static void resident(ServerLevel level,CampaignWorldData.Team team,int house,BlockPos pos){
        Villager villager=new Villager(EntityType.VILLAGER,level);
        villager.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,house%4*90,0);
        villager.setPersistenceRequired();villager.setNoAi(false);villager.setNoGravity(false);
        villager.addTag("rivercraft_city_resident");villager.addTag("rivercraft_city:1");villager.addTag("rivercraft_team:"+team.id);
        level.addFreshEntity(villager);
    }

    private static BlockPos local(BlockPos base,Direction facing,int x,int y,int z){
        return switch(facing){
            case NORTH->base.offset(-x,y,-z);case EAST->base.offset(z,y,-x);case WEST->base.offset(-z,y,x);default->base.offset(x,y,z);
        };
    }
    private static void put(ServerLevel level,BlockPos base,Direction facing,int x,int y,int z,BlockState state){
        Rotation rotation=switch(facing){case NORTH->Rotation.CLOCKWISE_180;case EAST->Rotation.COUNTERCLOCKWISE_90;case WEST->Rotation.CLOCKWISE_90;default->Rotation.NONE;};
        level.setBlock(local(base,facing,x,y,z),state.rotate(rotation),3);
    }
}

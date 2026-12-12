package com.rivercraft.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class CampaignDecorationGameTests {
    private static final int[][] OFFSETS={{0,0},{256,0},{512,0},{512,256},{256,256},{0,256},{-256,256}};

    @GameTest(template="tidal_pool",timeoutTicks=300)
    public static void storyDecorationsArePresentAndIdempotent(GameTestHelper test){
        ServerLevel sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null,"Forgotten Ocean missing");
        var team=teamAt(16000.5,sea.getSeaLevel()+2,16000.5);
        var second=teamAt(16000.5,sea.getSeaLevel()+2,16000.5);
        String[] quests={"Q03a","Q04a","Q05a","Q06a","Q07a"};
        Block[][] required={
            {Blocks.BARREL,OceanMaterials.LOG.get(),OceanMaterials.PLANKS.get(),Blocks.LANTERN},
            {Blocks.BLUE_WOOL,Blocks.BARREL,Blocks.CHEST,Blocks.DARK_OAK_FENCE,Blocks.LANTERN},
            {OceanMaterials.material("tideworn_slate"),OceanMaterials.material("royal_marble"),Blocks.CYAN_WOOL,Blocks.CAULDRON,OceanMaterials.REED.get(),Blocks.LANTERN},
            {OceanMaterials.material("royal_marble"),Blocks.BOOKSHELF,Blocks.BARREL,Blocks.LANTERN},
            {Blocks.CHISELED_STONE_BRICKS,Blocks.FLOWER_POT,Blocks.STONE_BRICKS,Blocks.CRACKED_STONE_BRICKS,Blocks.MOSSY_STONE_BRICKS,Blocks.LANTERN}
        };
        int ground=sea.getSeaLevel()+1;
        for(int city=2;city<=6;city++){
            team.activeQuest=quests[city-2];
            test.assertTrue(CampaignCities.prepare(sea,team),"Story island was not generated: "+city);
            test.assertTrue(team.flags.contains("city:"+city)&&team.flags.contains("city_decor_v1:"+city),
                "Decoration flags missing for site "+city);
            int cx=16000+OFFSETS[city][0],cz=16000+OFFSETS[city][1];
            for(Block block:required[city-2])
                test.assertTrue(findBlock(sea,cx,ground,cz,block)!=null,
                    "Physical decoration missing at site "+city+": "+block.getDescriptionId());
            BlockPos signature=findBlock(sea,cx,ground,cz,required[city-2][0]);
            // A repeated visit must not replace a player edit, even at the former position of a decorative block.
            sea.setBlockAndUpdate(signature,Blocks.GOLD_BLOCK.defaultBlockState());
            Map<BlockPos,BlockState> before=snapshot(sea,cx,ground,cz);
            test.assertTrue(!CampaignCities.prepare(sea,team),"Existing story site was regenerated: "+city);
            second.activeQuest=quests[city-2];
            test.assertTrue(!CampaignCities.prepare(sea,second),"Another crew rebuilt shared story site "+city);
            test.assertTrue(second.flags.contains("city:"+city)&&second.flags.contains("city_decor_v1:"+city),
                "Second crew did not inherit shared decoration access at site "+city);
            for(var entry:before.entrySet())
                test.assertTrue(sea.getBlockState(entry.getKey()).equals(entry.getValue()),
                    "Repeated or shared decoration changed "+entry.getKey()+" at site "+city);
            var data=CampaignWorldData.get(sea.getServer());
            var restored=CampaignWorldData.load(data.save(new net.minecraft.nbt.CompoundTag()));
            test.assertTrue(restored.hasCitySiteFlag(second,city,"built")&&restored.hasCitySiteFlag(second,city,"decor_v1"),
                "Shared decoration markers were not persisted at site "+city);
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void occupiedLegacyDecorationSitesAreRelocated(GameTestHelper test){
        ServerLevel sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null,"Forgotten Ocean missing");
        String[] quests={"Q03a","Q04a","Q05a","Q06a","Q07a"};
        int ground=sea.getSeaLevel()+1;
        StringBuilder failures=new StringBuilder();
        for(int city=2;city<=6;city++){
            var team=teamAt(32000.5+city*1024,ground+1,32000.5);
            team.activeQuest=quests[city-2];team.flags.add("city:"+city);
            int cx=32000+city*1024+OFFSETS[city][0],cz=32000+OFFSETS[city][1];
            for(int x=-16;x<=4;x++)for(int z=-12;z<=8;z++){
                sea.setBlockAndUpdate(new BlockPos(cx+x,ground,cz+z),Blocks.GRASS_BLOCK.defaultBlockState());
                for(int y=1;y<=12;y++)sea.setBlockAndUpdate(new BlockPos(cx+x,ground+y,cz+z),Blocks.AIR.defaultBlockState());
            }
            BlockPos obstruction=switch(city){
                case 2,6->new BlockPos(cx-5,ground+1,cz-5);
                case 3->new BlockPos(cx-5,ground+1,cz-4);
                case 4->new BlockPos(cx-5,ground+1,cz-5);
                case 5->new BlockPos(cx-8,ground+1,cz-5);
                default->throw new IllegalArgumentException();
            };
            sea.setBlockAndUpdate(obstruction,Blocks.GOLD_BLOCK.defaultBlockState());
            var data=CampaignWorldData.get(sea.getServer());
            data.markCitySiteFlag(team,city,"built");
            test.assertTrue(!CampaignCities.prepare(sea,team),"Registered legacy site was regenerated: "+city);
            test.assertTrue(sea.getBlockState(obstruction).is(Blocks.GOLD_BLOCK),
                "Decoration replaced a player block at site "+city);
            int actual,expected;
            Block[] blocks;
            String name;
            switch(city){
                case 2->{blocks=new Block[]{OceanMaterials.LOG.get()};expected=6;name="wreck logs";}
                case 3->{blocks=new Block[]{Blocks.BLUE_WOOL};expected=15;name="stall canopy";}
                case 4->{blocks=new Block[]{Blocks.CYAN_WOOL};expected=4;name="arch canopy";}
                case 5->{blocks=new Block[]{OceanMaterials.MARBLE_SLAB.get()};expected=3;name="column capstones";}
                case 6->{blocks=new Block[]{Blocks.STONE_BRICKS,Blocks.CRACKED_STONE_BRICKS,Blocks.MOSSY_STONE_BRICKS};expected=9;name="memorial wall";}
                default->throw new IllegalArgumentException();
            }
            actual=countBlocks(sea,cx,ground,cz,blocks);
            if(actual<expected)failures.append("site ").append(city).append(' ').append(name)
                .append(": ").append(actual).append('/').append(expected).append("; ");
        }
        test.assertTrue(failures.length()==0,"Incomplete decorations after occupied legacy placement: "+failures);
        test.succeed();
    }

    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void existingDrownedAreMovedToSurface(GameTestHelper test){
        ServerLevel sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null,"Forgotten Ocean missing");
        var team=new CampaignWorldData.Team(UUID.randomUUID(),UUID.randomUUID());
        team.homeX=20000.5;team.homeY=sea.getSeaLevel()+2;team.homeZ=20000.5;
        team.anchorX=team.homeX;team.anchorY=team.homeY;team.anchorZ=team.homeZ;
        team.activeQuest="Q06b";team.flags.add("city_origin");team.flags.add("cities_v3");
        team.flags.add("scene:Q06b");team.flags.add("spawned:Q06b:0");
        CampaignCities.prepare(sea,team);
        var player=new net.minecraft.server.level.ServerPlayer(sea.getServer(),sea,
            new com.mojang.authlib.GameProfile(UUID.randomUUID(),"drowned-migration"));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(sea.getServer(),connection,player);
        sea.addNewPlayer(player);
        net.minecraft.world.entity.monster.Drowned drowned=null;
        try{
            double x=team.anchorX+12,z=team.anchorZ+8;
            double expected=sea.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(x,team.anchorY,z)).getY()+.05;
            drowned=new net.minecraft.world.entity.monster.Drowned(net.minecraft.world.entity.EntityType.DROWNED,sea);
            drowned.moveTo(x,expected+8,z,0,0);drowned.setPersistenceRequired();
            drowned.addTag("rivercraft_team:"+team.id);drowned.addTag("rivercraft_q06b");sea.addFreshEntity(drowned);
            CampaignScenes.ensure(player,team);
            test.assertTrue(Math.abs(drowned.getY()-expected)<.001,
                "Legacy Q06b drowned stayed above ground: expected="+expected+", actual="+drowned.getY());
            drowned.moveTo(x,expected+3,z,0,0);
            CampaignScenes.ensure(player,team);
            test.assertTrue(Math.abs(drowned.getY()-(expected+3))<.001,
                "One-shot migration is still overriding combat movement");
            test.assertTrue(sea.getEntitiesOfClass(net.minecraft.world.entity.monster.Drowned.class,
                new net.minecraft.world.phys.AABB(BlockPos.containing(x,team.anchorY,z)).inflate(4,16,4),
                entity->entity.getTags().contains("rivercraft_q06b")&&entity.getTags().contains("rivercraft_team:"+team.id)).size()==1,
                "Q06b migration duplicated drowned");
        }finally{
            if(drowned!=null)drowned.discard();
            sea.removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            channel.finishAndReleaseAll();
        }
        test.succeed();
    }

    private static CampaignWorldData.Team teamAt(double x,double y,double z){
        var team=new CampaignWorldData.Team(UUID.randomUUID(),UUID.randomUUID());
        team.homeX=x;team.homeY=y;team.homeZ=z;
        team.anchorX=x;team.anchorY=y;team.anchorZ=z;
        team.flags.add("city_origin");team.flags.add("cities_v3");team.flags.add("shore_v1");
        return team;
    }

    private static BlockPos findBlock(ServerLevel level,int cx,int ground,int cz,Block block){
        for(int x=-10;x<=0;x++)for(int z=-7;z<=3;z++)for(int y=1;y<=8;y++){
            BlockPos pos=new BlockPos(cx+x,ground+y,cz+z);
            if(level.getBlockState(pos).is(block))return pos;
        }
        return null;
    }

    private static int countBlocks(ServerLevel level,int cx,int ground,int cz,Block... blocks){
        int count=0;
        for(int x=-16;x<=4;x++)for(int z=-12;z<=8;z++)for(int y=1;y<=10;y++){
            BlockState state=level.getBlockState(new BlockPos(cx+x,ground+y,cz+z));
            for(Block block:blocks)if(state.is(block)){count++;break;}
        }
        return count;
    }

    private static Map<BlockPos,BlockState> snapshot(ServerLevel level,int cx,int ground,int cz){
        Map<BlockPos,BlockState> result=new HashMap<>();
        for(int x=-10;x<=0;x++)for(int z=-7;z<=3;z++)for(int y=0;y<=8;y++){
            BlockPos pos=new BlockPos(cx+x,ground+y,cz+z);result.put(pos,level.getBlockState(pos));
        }
        return result;
    }
}

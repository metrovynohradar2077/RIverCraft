package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Prepared, repeatable interaction scenes. No terrain or player construction is overwritten. */
final class CampaignScenes {
    private static final Set<String> WATER_OBJECTS=Set.of("rescue_ladder","return_port");
    private record Spawn(String kind,int seq,double x,double z){}
    private record Npc(String role,double x,double z){}
    private CampaignScenes(){}

    static void reset(ServerPlayer player,CampaignWorldData.Team team){
        ServerLevel level=player.serverLevel();clear(level,team);
        team.sceneRevision++;team.substepMask=0;team.trialMask=0;team.flags.add("scene:"+team.activeQuest);
        CampaignCities.prepare(level,team);
        team.returnX=team.anchorX;team.returnY=team.anchorY;team.returnZ=team.anchorZ;
        CampaignWorldData.get(player.server).setDirty();
    }
    static void clear(ServerLevel level,CampaignWorldData.Team team){
        AABB area=sceneArea(level,team,720);
        for(CampaignObject object:level.getEntitiesOfClass(CampaignObject.class,area,o->team.id.equals(o.teamId())))object.discard();
        for(CampaignNpc npc:level.getEntitiesOfClass(CampaignNpc.class,area,n->team.id.equals(n.teamId())&&!"N_ILARA".equals(n.role())))npc.discard();
        for(CampaignRaider raider:level.getEntitiesOfClass(CampaignRaider.class,area,r->team.id.equals(r.teamId())))raider.discard();
    }
    private static AABB sceneArea(ServerLevel level,CampaignWorldData.Team team,int radius){
        double x=team.flags.contains("city_origin")?team.homeX:team.anchorX;
        double z=team.flags.contains("city_origin")?team.homeZ:team.anchorZ;
        return new AABB(x-radius,level.getMinBuildHeight(),z-radius,x+radius,level.getMaxBuildHeight(),z+radius);
    }
    static void ensure(ServerPlayer player,CampaignWorldData.Team team){
        if(!team.flags.contains("cities_v3"))reset(player,team);
        else if(!team.flags.contains("scene:"+team.activeQuest))reset(player,team);
        boolean built=CampaignCities.prepare(player.serverLevel(),team);
        CampaignCities.arrive(player,team);if(!built)CampaignCities.buildNext(player.serverLevel(),team);
        if(Set.of("Q01b","Q01c","Q02a").contains(team.activeQuest)){
            ensureShoreScene(player,team);
            return;
        }
        relocateSceneEntities(player.serverLevel(),team);
        if(team.flags.contains("spawned:"+team.activeQuest+":"+team.sceneRevision))return;
        ServerLevel level=player.serverLevel();String q=team.activeQuest;
        for(Spawn spawn:spawns(q))spawn(level,team,spawn);
        for(Npc npc:npcs(q))spawn(level,team,npc);
        if(q.equals("Q04a"))raider(level,team,"dummy",18,7);
        if(q.equals("Q04b")){raider(level,team,"patrol",24,-10);raider(level,team,"patrol",32,10);}
        if(q.equals("Q05c"))raider(level,team,"krol",35,0);
        if(q.equals("Q06b"))for(int i=0;i<4;i++){
            Drowned drowned=new Drowned(net.minecraft.world.entity.EntityType.DROWNED,level);
            double x=team.anchorX+12+i*2,z=team.anchorZ+8;
            drowned.moveTo(x,surface(level,x,z,team.anchorY),z,0,0);drowned.setPersistenceRequired();
            drowned.addTag("rivercraft_team:"+team.id);drowned.addTag("rivercraft_q06b");level.addFreshEntity(drowned);
        }
        if(q.equals("Q10a")||q.equals("Q10b"))kraken(level,team);
        if(q.equals("Q10c")||team.epilogueSeen){spawn(level,team,new Npc("N_ILARA",5,4));spawn(level,team,new Npc("N_ALMA",8,4));}
        team.flags.add("spawned:"+q+":"+team.sceneRevision);CampaignWorldData.get(player.server).setDirty();
    }
    /** Reconcile by team, role and kind so saves already marked "spawned" also receive the new evidence. */
    private static void ensureShoreScene(ServerPlayer player,CampaignWorldData.Team team){
        ServerLevel level=player.serverLevel();
        BlockPos home=BlockPos.containing(team.anchorX,team.anchorY,team.anchorZ);
        if(player.distanceToSqr(home.getX()+.5,player.getY(),home.getZ()+.5)>48*48)return;
        // Wait for existing entities to arrive from disk before creating any replacements.
        for(int x=(home.getX()-24)>>4;x<=(home.getX()+24)>>4;x++)
            for(int z=(home.getZ()-24)>>4;z<=(home.getZ()+24)>>4;z++)
                if(!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x,z)))return;
        String q=team.activeQuest;
        var npc=npcs(q).get(0);
        BlockPos speakerPosition=drySpot(level,home,(int)npc.x,(int)npc.z,null);
        BlockPos speaker=speakerPosition;
        boolean hasSpeaker=false;
        var local=new AABB(home).inflate(24,level.getMaxBuildHeight()-level.getMinBuildHeight(),24);
        for(CampaignNpc existing:level.getEntitiesOfClass(CampaignNpc.class,local,n->team.id.equals(n.teamId()))){
            if(!Set.of("N_ALMA","N_VES","N_LUK").contains(existing.role()))continue;
            if(!npc.role.equals(existing.role())){existing.discard();continue;}
            if(hasSpeaker){existing.discard();continue;}
            hasSpeaker=true;
            if(speaker!=null){standAt(existing,speaker);speaker=null;}
        }
        if(speaker!=null){
            CampaignNpc person=new CampaignNpc(level,team.id,npc.role);
            standAt(person,speaker);person.setNoGravity(true);level.addFreshEntity(person);
        }
        var clues=spawns(q);
        String kind=clues.isEmpty()?"":clues.get(0).kind;
        BlockPos clue=null;
        if(!clues.isEmpty()){
            var offset=clues.get(0);
            if(kind.equals("post")){
                BlockPos post=CampaignWorldData.get(level.getServer()).oldPierPosts.get(CampaignCities.shoreKey(team));
                if(post!=null && level.getBlockState(post).is(net.minecraft.world.level.block.Blocks.STRIPPED_DARK_OAK_LOG)
                    && level.isEmptyBlock(post.above()) && level.isEmptyBlock(post.above(2)))clue=post.above();
            }
            if(clue==null)clue=drySpot(level,home,(int)offset.x,(int)offset.z,speakerPosition);
        }
        boolean hasClue=false;
        for(CampaignObject existing:level.getEntitiesOfClass(CampaignObject.class,local,o->team.id.equals(o.teamId()))){
            if(!Set.of("post","ship_log").contains(existing.kind()))continue;
            if(!kind.equals(existing.kind())){existing.discard();continue;}
            if(hasClue){existing.discard();continue;}
            hasClue=true;
            if(clue!=null){standAt(existing,clue);clue=null;}
        }
        if(clue!=null){
            CampaignObject evidence=new CampaignObject(level,team.id,kind,0);
            standAt(evidence,clue);level.addFreshEntity(evidence);
        }
    }

    private static BlockPos drySpot(ServerLevel level,BlockPos home,int dx,int dz,BlockPos occupied){
        BlockPos center=home.offset(dx,0,dz);
        for(BlockPos column:BlockPos.spiralAround(center,14,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)){
            BlockPos feet=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column);
            BlockPos ground=feet.below();
            if(Math.abs(feet.getY()-home.getY())>6 || feet.equals(occupied) || feet.distManhattan(home)<3)continue;
            var support=level.getBlockState(ground);
            if(!level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above()) || !support.getFluidState().isEmpty()
                || support.is(ForgottenOcean.GATE.get()) || support.is(net.minecraft.tags.BlockTags.LOGS)
                || !support.isFaceSturdy(level,ground,net.minecraft.core.Direction.UP))continue;
            return feet;
        }
        return null;
    }

    private static void standAt(Entity entity,BlockPos feet){
        double x=feet.getX()+.5,y=feet.getY(),z=feet.getZ()+.5;
        if(entity.distanceToSqr(x,y,z)>.001)entity.moveTo(x,y,z,entity.getYRot(),0);
    }

    private static void spawn(ServerLevel level,CampaignWorldData.Team team,Spawn spawn){
        CampaignObject object=new CampaignObject(level,team.id,spawn.kind,spawn.seq);
        double x=team.anchorX+spawn.x,z=team.anchorZ+spawn.z,y=surface(level,x,z,team.anchorY);
        if(WATER_OBJECTS.contains(spawn.kind)){
            BlockPos water=findWater(level,x,z,team.anchorY);
            if(water!=null){x=water.getX()+.5;y=water.getY()+1.05;z=water.getZ()+.5;}
        }
        object.moveTo(x,y,z,0,0);object.attempt(team.battleAttempt);level.addFreshEntity(object);
    }
    private static void spawn(ServerLevel level,CampaignWorldData.Team team,Npc npc){
        if(npc.role.equals("N_ILARA")){
            var old=level.getEntitiesOfClass(CampaignNpc.class,sceneArea(level,team,720),n->team.id.equals(n.teamId())&&n.role().equals("N_ILARA"));
            if(!old.isEmpty())return;
        }
        CampaignNpc entity=new CampaignNpc(level,team.id,npc.role);double x=team.anchorX+npc.x,z=team.anchorZ+npc.z;
        entity.moveTo(x,surface(level,x,z,team.anchorY),z,0,0);entity.setNoGravity(true);level.addFreshEntity(entity);
    }
    private static void raider(ServerLevel level,CampaignWorldData.Team team,String kind,double x,double z){
        CampaignRaider entity=new CampaignRaider(level,team.id,kind,team.battleAttempt);
        BlockPos water=findWater(level,team.anchorX+x,team.anchorZ+z,team.anchorY);
        double wx=water==null?team.anchorX+x:water.getX()+.5,wz=water==null?team.anchorZ+z:water.getZ()+.5;
        double wy=water==null?team.anchorY:water.getY()+1.05;entity.moveTo(wx,wy,wz,0,0);
        if(kind.equals("krol"))entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(180);
        entity.setHealth(entity.getMaxHealth());level.addFreshEntity(entity);
    }
    private static void kraken(ServerLevel level,CampaignWorldData.Team team){
        AABB area=new AABB(team.anchorX-180,level.getMinBuildHeight(),team.anchorZ-180,team.anchorX+180,level.getMaxBuildHeight(),team.anchorZ+180);
        var existing=level.getEntitiesOfClass(Kraken.class,area,k->team.id.equals(k.teamId()));
        if(!existing.isEmpty()){existing.get(0).phase(team.separationCommitted?Math.max(1,team.battlePhase):0);return;}
        Kraken kraken=new Kraken(level,team.id,++team.battleAttempt);kraken.phase(team.separationCommitted?Math.max(1,team.battlePhase):0);
        BlockPos water=findWater(level,team.anchorX+96,team.anchorZ,team.anchorY);
        double x=water==null?team.anchorX+96:water.getX()+.5,z=water==null?team.anchorZ:water.getZ()+.5;
        double y=water==null?team.anchorY:water.getY()+1.05;kraken.moveTo(x,y-2,z,180,0);level.addFreshEntity(kraken);
        CampaignWorldData.get(level.getServer()).setDirty();
    }
    private static double surface(ServerLevel level,double x,double z,double fallback){
        BlockPos center=BlockPos.containing(x,fallback,z);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,center).getY()+.05;
    }
    private static void relocateSceneEntities(ServerLevel level,CampaignWorldData.Team team){
        for(CampaignObject object:objects(level,team)){
            if(WATER_OBJECTS.contains(object.kind())){
                BlockPos below=BlockPos.containing(object.getX(),object.getY()-.10,object.getZ());
                if(level.getFluidState(below).is(net.minecraft.tags.FluidTags.WATER))continue;
                BlockPos water=findWater(level,object.getX(),object.getZ(),team.anchorY);
                if(water!=null)object.moveTo(water.getX()+.5,water.getY()+1.05,water.getZ()+.5,object.getYRot(),0);
            }else{
                double y=surface(level,object.getX(),object.getZ(),team.anchorY);
                if(Math.abs(object.getY()-y)>.20)object.moveTo(object.getX(),y,object.getZ(),object.getYRot(),0);
            }
        }
        AABB area=sceneArea(level,team,720);
        for(CampaignNpc npc:level.getEntitiesOfClass(CampaignNpc.class,area,n->team.id.equals(n.teamId()))){
            boolean ilara=npc.role().equals("N_ILARA");if(ilara&&!team.rescueCommitted)continue;
            double x=ilara?team.anchorX+5:npc.getX(),z=ilara?team.anchorZ+4:npc.getZ();
            double y=surface(level,x,z,team.anchorY);
            if(Math.abs(npc.getY()-y)>.20||ilara&&npc.distanceToSqr(x,y,z)>.25)npc.moveTo(x,y,z,npc.getYRot(),0);
        }
        // Migrate drowned already spawned by 7.4.2 once; later vertical movement belongs to combat AI.
        if(team.flags.add("q06b_surface_v1")){
            for(Drowned drowned:level.getEntitiesOfClass(Drowned.class,area,
                entity->entity.getTags().contains("rivercraft_team:"+team.id)&&entity.getTags().contains("rivercraft_q06b"))){
                double y=surface(level,drowned.getX(),drowned.getZ(),team.anchorY);
                if(Math.abs(drowned.getY()-y)>.20)drowned.moveTo(drowned.getX(),y,drowned.getZ(),drowned.getYRot(),0);
            }
            CampaignWorldData.get(level.getServer()).setDirty();
        }
    }
    static BlockPos findWater(ServerLevel level,double x,double z,double fallback){
        BlockPos center=BlockPos.containing(x,fallback,z);
        for(int radius=0;radius<=64;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(radius>0&&Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            for(int dy=4;dy>=-10;dy--){
                BlockPos pos=center.offset(dx,dy,dz);if(openWater(level,pos))return pos;
            }
        }
        return null;
    }
    private static boolean openWater(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||!level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
            ||!level.getFluidState(pos.below()).is(net.minecraft.tags.FluidTags.WATER)
            ||level.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.WATER))return false;
        for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
            BlockPos near=pos.offset(dx,0,dz);
            if(!level.hasChunkAt(near)||!level.getFluidState(near).is(net.minecraft.tags.FluidTags.WATER)
                ||!level.getBlockState(near.above()).isAir())return false;
        }
        return true;
    }
    static List<CampaignObject> objects(ServerLevel level,CampaignWorldData.Team team){
        return level.getEntitiesOfClass(CampaignObject.class,new AABB(team.anchorX-200,level.getMinBuildHeight(),team.anchorZ-200,
            team.anchorX+200,level.getMaxBuildHeight(),team.anchorZ+200),o->team.id.equals(o.teamId()));
    }
    static CampaignObject object(ServerLevel level,CampaignWorldData.Team team,String kind,int seq){
        for(CampaignObject object:objects(level,team))if(object.kind().equals(kind)&&(seq<0||object.seq()==seq))return object;return null;
    }
    static Vec3 position(CampaignObject object){return object.position();}

    private static List<Npc> npcs(String q){return switch(q){
        case "Q01b"->List.of(new Npc("N_ALMA",8,-4));
        case "Q01c","Q03c","Q07c"->List.of(new Npc("N_VES",3,3));
        case "Q02a","Q03a"->List.of(new Npc("N_LUK",3,3));
        case "Q02c","Q08a"->List.of(new Npc("N_OSIP",4,3));
        case "Q04a"->List.of(new Npc("N_ROAN",3,3));
        case "Q05a"->List.of(new Npc("N_FERRY",3,3));
        case "Q06a","Q07b","Q09a"->List.of(new Npc("N_MARA",3,3));
        case "Q06b","Q06c","Q09b","Q09c"->List.of(new Npc("N_YAR",3,3));
        default->List.of();};}
    private static List<Spawn> spawns(String q){
        List<Spawn> s=new ArrayList<>();switch(q){
            case "Q01b"->s.add(new Spawn("post",0,3,-2));
            case "Q02a"->s.add(new Spawn("ship_log",0,6,-3));
            case "Q02b"->s.add(new Spawn("light_echo",1,8,4));
            case "Q03a"->s.add(new Spawn("cargo_lock",0,10,4));
            case "Q03b"->s.add(new Spawn("bulkhead",0,10,4));
            case "Q04c"->s.add(new Spawn("archive",0,10,4));
            case "Q05a"->s.add(new Spawn("veil_gate",0,10,4));
            case "Q05b"->s.add(new Spawn("lamp_parts",0,10,4));
            case "Q06a"->s.add(new Spawn("lift",0,10,4));
            case "Q06c"->s.add(new Spawn("crown_bell",0,10,4));
            case "Q07a"->s.add(new Spawn("hospital_record",0,10,4));
            case "Q07b"->{
                s.add(new Spawn("e07_2",0,6,5));s.add(new Spawn("e07_3",0,9,5));
                for(int i=0;i<4;i++)s.add(new Spawn("pennant_slot",i,12+i*3,5));
                for(int i=0;i<3;i++)s.add(new Spawn("evidence_slot",i,13+i*3,8));
                s.add(new Spawn("watch_restore",0,25,5));
            }
            case "Q08b"->s.add(new Spawn("captain_frame",0,10,4));
            case "Q09a"->{for(int i=0;i<4;i++)s.add(new Spawn("gallery_table",i,7+i*4,5));}
            case "Q09b","Q10a"->s.add(new Spawn("bell_bowl",0,10,4));
            case "Q09c"->s.add(new Spawn("final_marker",0,10,4));
            case "Q10c"->{s.add(new Spawn("return_port",0,20,0));s.add(new Spawn("memorial_frame",0,12,5));}
            default->{} }
        return s;
    }
}

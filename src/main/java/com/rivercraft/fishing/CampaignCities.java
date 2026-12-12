package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Seven natural story islands, with exactly one medieval city located away from the spawn island. */
final class CampaignCities {
    private static final int[][] OFFSETS={{0,0},{256,0},{512,0},{512,256},{256,256},{0,256},{-256,256}};
    private static final int CITY_ISLAND=1;
    static CampaignJournal.Place journalPlace(CampaignWorldData.Team team,int city){
        if(!team.flags.contains("city_origin") || !team.flags.contains("city:"+city))return null;
        return new CampaignJournal.Place(city,(int)Math.round(team.homeX)+OFFSETS[city][0],
            (int)Math.round(team.homeZ)+OFFSETS[city][1]);
    }
    private CampaignCities(){}

    static final String PORTAL_TICK_TAG="rc_ocean_portal_tick";

    /** Prepares Island 0 and pre-loads landing chunks BEFORE the portal teleport so transition is a single smooth hop. */
    static void prepareStarterBeforeArrival(ServerLevel level,ServerPlayer traveller,BlockPos gatePos){
        preloadArea(level,gatePos,1);
        CampaignWorldData data=CampaignWorldData.get(level.getServer());
        boolean newTeam=data.team(traveller)==null;
        CampaignWorldData.Team team=data.ensureTeamAt(traveller,gatePos.getX()+.5,gatePos.getY()+1.0,gatePos.getZ()+.5);
        if(newTeam){
            team.homeX=team.anchorX;team.homeY=team.anchorY;team.homeZ=team.anchorZ;
            team.flags.add("city_origin");team.flags.add("cities_v3");
        }else if(!team.flags.contains("city_origin")){
            if("Q01a".equals(team.activeQuest) && !team.flags.contains("city:0")){
                team.anchorX=gatePos.getX()+.5;team.anchorY=gatePos.getY()+1.0;team.anchorZ=gatePos.getZ()+.5;
            }
            team.homeX=team.anchorX;team.homeY=team.anchorY;team.homeZ=team.anchorZ;
            team.flags.add("city_origin");
        }
        if(!team.flags.contains("cities_v3")){
            clearLegacyCities(level,team);
            team.flags.removeIf(flag->flag.startsWith("city:")||flag.equals("cities_v2"));
            team.flags.add("cities_v3");
        }
        prepareShore(level,team);
        if(!team.flags.contains("scene:"+team.activeQuest)){
            team.flags.add("scene:"+team.activeQuest);
        }
        int city=CampaignQuest.cityIndex(team.activeQuest);
        if(city==0){
            team.anchorX=team.homeX;team.anchorZ=team.homeZ;team.anchorY=gatePos.getY()+1.0;
        }
        // Mark portal arrival so CampaignCities.arrive() never performs a delayed second teleport after stepping through a gate.
        team.flags.add("arrived:"+team.sceneRevision+":"+traveller.getUUID());
        traveller.getPersistentData().putLong(PORTAL_TICK_TAG,level.getGameTime());
        data.setDirty();
    }

    static void preloadArea(ServerLevel level,BlockPos center,int chunkRadius){
        int cx=center.getX()>>4,cz=center.getZ()>>4;
        for(int dx=-chunkRadius;dx<=chunkRadius;dx++)
            for(int dz=-chunkRadius;dz<=chunkRadius;dz++)
                level.getChunk(cx+dx,cz+dz);
    }

    /** Prepares the active island and returns true when new terrain was built. */
    static boolean prepare(ServerLevel level,CampaignWorldData.Team team){
        CampaignWorldData data=CampaignWorldData.get(level.getServer());
        if(!team.flags.contains("city_origin")){
            team.homeX=team.anchorX;team.homeY=team.anchorY;team.homeZ=team.anchorZ;team.flags.add("city_origin");
        }
        if(!team.flags.contains("cities_v3")){
            clearLegacyCities(level,team);team.flags.removeIf(flag->flag.startsWith("city:")||flag.equals("cities_v2"));
            team.flags.add("cities_v3");data.setDirty();
        }
        if(!team.flags.contains("shore_v1"))prepareShore(level,team);
        int city=CampaignQuest.cityIndex(team.activeQuest);
        team.anchorX=team.homeX+OFFSETS[city][0];team.anchorZ=team.homeZ+OFFSETS[city][1];
        BlockPos anchorTop=levelTop(level,BlockPos.containing(team.anchorX,level.getSeaLevel()+2,team.anchorZ));
        team.anchorY=Math.max(level.getSeaLevel()+2,anchorTop.getY()+.05);
        if(team.flags.contains("city:"+city)){
            data.markCitySiteFlag(team,city,"built");
            ensureDecorations(level,team,city);return false;
        }
        if(data.hasCitySiteFlag(team,city,"built")){
            // Another crew already built this exact physical site. Reuse it without resetting player edits or residents.
            team.flags.add("city:"+city);team.flags.remove("story_island");data.setDirty();
            ensureDecorations(level,team,city);return false;
        }
        generate(level,team,city);data.markCitySiteFlag(team,city,"built");ensureDecorations(level,team,city);return true;
    }

    static void buildNext(ServerLevel level,CampaignWorldData.Team team){
        // Story islands are prepared on demand when a team reaches them to avoid hitching after dimension arrival.
    }

    static void arrive(ServerPlayer player,CampaignWorldData.Team team){
        // Never force-teleport the player or their ship upon catching fish or advancing quests:
        // players remain right where they are (on shore or aboard ship) and sail via journal coordinates.
        String key="arrived:"+team.sceneRevision+":"+player.getUUID();
        if(team.flags.add(key))CampaignWorldData.get(player.server).setDirty();
    }

    private static BlockPos levelTop(ServerLevel level,BlockPos pos){return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos);}

    private static void generate(ServerLevel level,CampaignWorldData.Team team,int city){
        int cx=(int)Math.round(team.homeX)+OFFSETS[city][0],cz=(int)Math.round(team.homeZ)+OFFSETS[city][1],ground=level.getSeaLevel()+1;
        if(city==CITY_ISLAND){
            // Watch Lighthouse city island: keep exact 76x68 platform and 30-house city layout untouched.
            for(int dx=-76;dx<=76;dx++)for(int dz=-68;dz<=68;dz++){
                double d=dx*dx/(76.0*76.0)+dz*dz/(68.0*68.0);if(d>1)continue;
                for(int y=ground;y>=ground-3;y--){
                    Block block=y==ground?(d>.78?Blocks.SAND:Blocks.GRASS_BLOCK):y==ground-1?Blocks.DIRT:Blocks.SANDSTONE;
                    natural(level,new BlockPos(cx+dx,y,cz+dz),block.defaultBlockState());
                }
                for(int y=ground+1;y<=ground+16;y++){
                    BlockPos pos=new BlockPos(cx+dx,y,cz+dz);BlockState current=level.getBlockState(pos);
                    if(!current.isAir()&&(current.canBeReplaced()||current.is(BlockTags.LOGS)||current.is(BlockTags.LEAVES)))
                        level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
                }
            }
            CampaignCityBuilder.build(level,team,cx,ground,cz);
        }else if(city!=0){
            // Non-city story islands (2..6): natural hilly island (no huge flat field) with blended story clearing.
            generateNaturalStoryIsland(level,cx,cz,ground,city);
        }
        team.flags.add("city:"+city);team.flags.remove("story_island");CampaignWorldData.get(level.getServer()).setDirty();
    }

    /** One-time cosmetic upgrade, including saves where the original island was already generated. */
    private static void ensureDecorations(ServerLevel level,CampaignWorldData.Team team,int city){
        CampaignWorldData data=CampaignWorldData.get(level.getServer());
        boolean decoratedInPreviousVersion=team.flags.contains("city_decor_v1:"+city);
        if(team.flags.add("city_decor_v1:"+city))data.setDirty();
        if(!data.markCitySiteFlag(team,city,"decor_v1")||decoratedInPreviousVersion)return;
        int cx=(int)Math.round(team.homeX)+OFFSETS[city][0],cz=(int)Math.round(team.homeZ)+OFFSETS[city][1];
        int ground=level.getSeaLevel()+1;
        if(city==CITY_ISLAND)CampaignCityBuilder.polishInteriors(level,cx,ground,cz);
        else if(city>=2)decorateStorySite(level,cx,cz,ground,city);
        data.setDirty();
    }

    /** Distinct silhouettes on the west side; quest objects and NPCs remain clear in the centre and east. */
    private static void decorateStorySite(ServerLevel level,int cx,int cz,int ground,int city){
        switch(city){
            case 2->{
                // Wreck Island: a broken keel, exposed ribs and scattered cargo.
                decorWreck(level,cx-8,cz-5,ground);
                decorObject(level,cx-7,cz-1,ground,Blocks.BARREL.defaultBlockState());
                decorObject(level,cx-6,cz,ground,OceanMaterials.PLANKS.get().defaultBlockState());
                decorLantern(level,cx-8,cz+3,ground);
            }
            case 3->{
                // Glass Roadstead: a blue market shelter, supply stacks and a rough barricade.
                decorStall(level,cx-5,cz-4,ground,Blocks.BLUE_WOOL);
                for(int x=-8;x<=-4;x++)decorObject(level,cx+x,cz,ground,Blocks.DARK_OAK_FENCE.defaultBlockState());
                decorObject(level,cx-1,cz-6,ground,Blocks.BARREL.defaultBlockState());
                decorObject(level,cx-1,cz-5,ground,Blocks.CHEST.defaultBlockState());
                decorLantern(level,cx-8,cz+4,ground);
            }
            case 4->{
                // The Veil: a small astral arch and a quiet ritual corner.
                decorArch(level,cx-5,cz-5,ground);
                decorObject(level,cx-7,cz,ground,Blocks.CAULDRON.defaultBlockState());
                decorObject(level,cx-1,cz-6,ground,OceanMaterials.REED.get().defaultBlockState());
                decorObject(level,cx-2,cz-6,ground,OceanMaterials.REED.get().defaultBlockState());
                decorLantern(level,cx-8,cz+3,ground);
            }
            case 5->{
                // The Crown: broken marble columns and an open-air archive.
                decorColumn(level,cx-8,cz-5,ground,3);
                decorColumn(level,cx-5,cz-5,ground,2);
                decorColumn(level,cx-2,cz-5,ground,3);
                decorObject(level,cx-5,cz,ground,Blocks.BOOKSHELF.defaultBlockState());
                decorObject(level,cx-4,cz,ground,Blocks.BARREL.defaultBlockState());
                decorLantern(level,cx-8,cz+3,ground);
            }
            case 6->{
                // Sunken Ward: a cracked memorial wall and remnants of the old chamber.
                decorMemorial(level,cx-8,cz-5,ground);
                decorObject(level,cx-6,cz,ground,Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                decorObject(level,cx-5,cz,ground,Blocks.FLOWER_POT.defaultBlockState());
                decorLantern(level,cx-8,cz+3,ground);
            }
            default->{}
        }
    }

    private static BlockState log(Direction.Axis axis){
        return OceanMaterials.LOG.get().defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,axis);
    }

    private static BlockPos siteGround(ServerLevel level,int x,int z,int ground){
        int y=naturalGroundY(level,x,z,ground);if(y<ground||y>ground+3)return null;
        BlockPos feet=new BlockPos(x,y+1,z);
        BlockState support=level.getBlockState(feet.below());
        boolean natural=support.is(Blocks.GRASS_BLOCK)||support.is(Blocks.DIRT)||support.is(Blocks.COARSE_DIRT)
            ||support.is(Blocks.SAND)||support.is(Blocks.SANDSTONE)||support.is(Blocks.MOSSY_COBBLESTONE)
            ||support.is(OceanMaterials.material("tideworn_slate"));
        return natural&&level.isEmptyBlock(feet)?feet:null;
    }

    private static boolean decor(ServerLevel level,BlockPos pos,BlockState state){
        return level.isEmptyBlock(pos)&&level.setBlock(pos,state,3);
    }

    private static void decorObject(ServerLevel level,int x,int z,int ground,BlockState state){
        // Generated edge foliage can occupy the preferred cell. Use the nearest clear natural support
        // instead of silently losing the prop, but never replace foliage or player-built blocks.
        for(int radius=0;radius<=4;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            BlockPos feet=siteGround(level,x+dx,z+dz,ground);
            if(feet!=null&&decor(level,feet,state))return;
        }
    }

    private static void decorLantern(ServerLevel level,int x,int z,int ground){
        for(int radius=0;radius<=4;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            BlockPos feet=siteGround(level,x+dx,z+dz,ground);
            if(feet!=null&&level.isEmptyBlock(feet.above())&&decor(level,feet,Blocks.DARK_OAK_FENCE.defaultBlockState())
                &&decor(level,feet.above(),Blocks.LANTERN.defaultBlockState()))return;
        }
    }

    private static void decorWreck(ServerLevel level,int x,int z,int ground){
        BlockPos start=decorLineSite(level,x,z,ground);if(start==null)return;
        for(int local=-8;local<=-3;local++){
            BlockPos feet=siteGround(level,start.getX()+local+8,start.getZ(),ground);
            decor(level,feet,local%2==0?log(Direction.Axis.X):OceanMaterials.PLANKS.get().defaultBlockState());
            if(local==-8||local==-5||local==-3)decor(level,feet.above(),log(Direction.Axis.Y));
        }
    }

    private static void decorMemorial(ServerLevel level,int x,int z,int ground){
        BlockPos start=decorLineSite(level,x,z,ground);if(start==null)return;
        for(int local=-8;local<=-3;local++){
            BlockPos feet=siteGround(level,start.getX()+local+8,start.getZ(),ground);
            BlockState stone=local%3==0?Blocks.MOSSY_STONE_BRICKS.defaultBlockState():local%2==0?Blocks.CRACKED_STONE_BRICKS.defaultBlockState():Blocks.STONE_BRICKS.defaultBlockState();
            decor(level,feet,stone);
            if(local==-8||local==-5||local==-3)decor(level,feet.above(),stone);
        }
    }

    /** Finds six naturally supported columns with two free blocks each, preserving the whole line. */
    private static BlockPos decorLineSite(ServerLevel level,int x,int z,int ground){
        for(int radius=0;radius<=4;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            BlockPos first=null;boolean valid=true;
            for(int i=0;i<6;i++){
                BlockPos feet=siteGround(level,x+dx+i,z+dz,ground);
                if(feet==null||!level.isEmptyBlock(feet.above())){valid=false;break;}
                if(first==null)first=feet;
            }
            if(valid)return first;
        }
        return null;
    }

    /** Validates a complete flat footprint before placing anything, including roofs and capstones. */
    private static BlockPos decorFlatSite(ServerLevel level,int x,int z,int ground,int radiusX,int radiusZ,int height){
        for(int radius=0;radius<=4;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            BlockPos center=siteGround(level,x+dx,z+dz,ground);if(center==null)continue;
            boolean valid=true;
            for(int ox=-radiusX;ox<=radiusX&&valid;ox++)for(int oz=-radiusZ;oz<=radiusZ&&valid;oz++){
                BlockPos feet=siteGround(level,center.getX()+ox,center.getZ()+oz,ground);
                if(feet==null||feet.getY()!=center.getY()){valid=false;break;}
                for(int y=0;y<height;y++)if(!level.isEmptyBlock(feet.above(y))){valid=false;break;}
            }
            if(valid)return center;
        }
        return null;
    }

    private static void decorColumn(ServerLevel level,int x,int z,int ground,int height){
        BlockPos feet=decorFlatSite(level,x,z,ground,0,0,height+1);if(feet==null)return;
        for(int y=0;y<height;y++)decor(level,feet.above(y),OceanMaterials.material("royal_marble").defaultBlockState());
        decor(level,feet.above(height),OceanMaterials.MARBLE_SLAB.get().defaultBlockState());
    }

    private static void decorStall(ServerLevel level,int x,int z,int ground,Block canopy){
        BlockPos center=decorFlatSite(level,x,z,ground,2,1,4);if(center==null)return;
        for(int dx:new int[]{-2,2})for(int y=0;y<3;y++)
            decor(level,center.offset(dx,y,0),OceanMaterials.LOG.get().defaultBlockState());
        for(int dx=-2;dx<=2;dx++)for(int dz=-1;dz<=1;dz++)decor(level,center.offset(dx,3,dz),canopy.defaultBlockState());
        decor(level,center,Blocks.BARREL.defaultBlockState());
    }

    private static void decorArch(ServerLevel level,int x,int z,int ground){
        BlockPos center=decorFlatSite(level,x,z,ground,2,0,4);if(center==null)return;
        for(int dx:new int[]{-2,2}){
            BlockPos foot=siteGround(level,center.getX()+dx,center.getZ(),ground);
            for(int y=0;y<3;y++)decor(level,foot.above(y),OceanMaterials.material("tideworn_slate").defaultBlockState());
        }
        for(int dx=-2;dx<=2;dx++)decor(level,center.offset(dx,3,0),dx==0?OceanMaterials.material("royal_marble").defaultBlockState():Blocks.CYAN_WOOL.defaultBlockState());
        decor(level,center.above(2),Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING,true));
    }

    private static void decorateOuterIsland(ServerLevel level,int cx,int cz){
        int sea=level.getSeaLevel();
        int centerGround=naturalGroundY(level,cx,cz,sea+1);
        BlockState slate=OceanMaterials.material("tideworn_slate").defaultBlockState();
        BlockState mossy=Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        BlockState coarse=Blocks.COARSE_DIRT.defaultBlockState();
        BlockState grass=Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState dirt=Blocks.DIRT.defaultBlockState();
        for(int dx=-13;dx<=13;dx++)for(int dz=-13;dz<=13;dz++){
            double dist=Math.hypot(dx,dz);
            double wobble=OceanLayout.value(7321L,(cx+dx)/7.0,(cz+dz)/7.0)*1.35;
            double eff=dist+wobble;
            if(eff>12.5)continue;
            int px=cx+dx,pz=cz+dz;
            int origY=naturalGroundY(level,px,pz,centerGround);
            // Smoothly feather terrain height over r=5.0..12.0 so there are never artificial flat plateaus or cliffs.
            double t=Math.max(0.0,Math.min(1.0,(eff-5.0)/7.0));
            double blend=t*t*(3.0-2.0*t);
            int targetY=(int)Math.round(centerGround+(origY-centerGround)*blend);
            if(targetY<sea+1 && eff<6.5)targetY=sea+1;
            if(targetY<sea)continue; // Preserve natural bays and shoreline water outside the tiny camp core.
            if(targetY>origY){
                for(int y=origY+1;y<=targetY;y++){
                    BlockState fill=y==targetY?grass:dirt;
                    natural(level,new BlockPos(px,y,pz),fill);
                }
            }else if(targetY<origY && eff<9.5){
                for(int y=origY;y>targetY;y--){
                    BlockPos p=new BlockPos(px,y,pz);
                    if(isNaturalTerrain(level.getBlockState(p)))level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
                }
            }
            // Clear small foliage/trunks strictly in the compact inner camp clearing so spawn & sightlines stay open.
            if(eff<=5.4){
                for(int y=targetY+1;y<=targetY+6;y++){
                    BlockPos p=new BlockPos(px,y,pz);
                    BlockState cur=level.getBlockState(p);
                    if(!cur.isAir()&&(cur.canBeReplaced()||cur.is(BlockTags.LOGS)||cur.is(BlockTags.LEAVES)))
                        level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
                }
                double hash=Math.abs(OceanLayout.value(9917L,px*.73,pz*.73));
                BlockState top;
                if(eff<=4.0 && hash>.48)top=slate;
                else if(eff<=4.6 && hash>.28)top=coarse;
                else top=grass;
                natural(level,new BlockPos(px,targetY,pz),top);
            }else if(eff<=11.5){
                // Organic edge foliage, moss tufts and rocks blending the clearing seamlessly into surrounding hills.
                double n=OceanLayout.value(4409L,px*.61,pz*.61);
                BlockPos above=new BlockPos(px,targetY+1,pz);
                if(level.getBlockState(above).isAir()){
                    if(n>.74 && eff>6.4 && eff<10.5){
                        natural(level,above,n>.84?slate:mossy);
                    }else if(n>.36 && n<.52 && level.getBlockState(new BlockPos(px,targetY,pz)).is(Blocks.GRASS_BLOCK)){
                        natural(level,above,n>.48?OceanMaterials.REED.get().defaultBlockState():n>.42?Blocks.FERN.defaultBlockState():Blocks.GRASS.defaultBlockState());
                    }
                }
            }
        }
        // Two weathered camp lantern posts & natural rock/log accents flanking the story clearing.
        int[][] lamps={{-5,-2},{5,2}};
        for(int[] offset:lamps){
            int lx=cx+offset[0],lz=cz+offset[1];
            int ly=naturalGroundY(level,lx,lz,centerGround);
            if(ly<sea+1)continue;
            BlockPos post=new BlockPos(lx,ly+1,lz);
            if(level.getBlockState(post).isAir() && level.getBlockState(post.above()).isAir()){
                level.setBlock(post,Blocks.DARK_OAK_FENCE.defaultBlockState(),3);
                level.setBlock(post.above(),Blocks.LANTERN.defaultBlockState(),3);
            }
        }
        // Small weathered supply nook (astral log bench & barrel) on the clearing edge.
        int bx=cx-3,bz=cz+4;
        int by=naturalGroundY(level,bx,bz,centerGround);
        if(by>=sea+1){
            BlockPos barrel=new BlockPos(bx,by+1,bz);
            if(level.getBlockState(barrel).isAir())level.setBlock(barrel,Blocks.BARREL.defaultBlockState(),3);
            BlockPos seat=new BlockPos(bx+1,by+1,bz);
            if(level.getBlockState(seat).isAir())level.setBlock(seat,OceanMaterials.ASTRAL_SLAB.get().defaultBlockState(),3);
        }
    }

    /** Sculpted natural non-city story islands (2..6) with rolling relief, sandy shores and a modest clearing. */
    private static void generateNaturalStoryIsland(ServerLevel level,int cx,int cz,int ground,int city){
        long seed=73200L+city*1009L;
        for(int dx=-40;dx<=40;dx++)for(int dz=-36;dz<=36;dz++){
            double wobble=1.0+0.18*OceanLayout.value(seed,(cx+dx)/14.0,(cz+dz)/14.0);
            double d=(dx*dx)/(38.0*38.0)+(dz*dz)/(34.0*34.0);
            if(d>wobble*wobble)continue;
            double edge=Math.sqrt(d)/wobble;
            double hill=edge<.82?(1.0-edge/.82)*3.2*(.5+.5*OceanLayout.fbm(seed+17,(cx+dx)/16.0,(cz+dz)/16.0,2)):0.0;
            // Gently level only the modest central clearing (r <= 12) so quest props sit comfortably.
            double clearT=Math.max(0.0,Math.min(1.0,(Math.hypot(dx,dz)-6.0)/8.0));
            int topY=ground+(int)Math.round(hill*clearT*clearT*(3.0-2.0*clearT));
            for(int y=topY;y>=ground-3;y--){
                Block block=y==topY?(edge>.80?Blocks.SAND:Blocks.GRASS_BLOCK):y==topY-1?Blocks.DIRT:Blocks.SANDSTONE;
                natural(level,new BlockPos(cx+dx,y,cz+dz),block.defaultBlockState());
            }
            int clearTop=Math.max(topY+12,level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                new BlockPos(cx+dx,topY+12,cz+dz)).getY());
            for(int y=topY+1;y<=clearTop;y++){
                BlockPos pos=new BlockPos(cx+dx,y,cz+dz);BlockState current=level.getBlockState(pos);
                if(!current.isAir()&&(isNaturalTerrain(current)||current.is(BlockTags.LOGS)||current.is(BlockTags.LEAVES)))
                    level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
            }
        }
        decorateOuterIsland(level,cx,cz);
    }

    /** Preserve the beach terrain. Old camp pieces have no owner tag, so require a complete fingerprint. */
    private static void prepareShore(ServerLevel level,CampaignWorldData.Team team){
        if(!team.flags.add("shore_v1"))return;
        int x=(int)Math.round(team.homeX),z=(int)Math.round(team.homeZ);
        if(team.flags.contains("city:0"))retireOldCamp(level,x,z);
        var data=CampaignWorldData.get(level.getServer());
        data.oldPierPosts.computeIfAbsent(shoreKey(team),ignored->placeOldPier(level,x,z));
        team.flags.add("city:0");
        team.flags.remove("story_island");
        data.markCitySiteFlag(team,0,"built");
        CampaignWorldData.get(level.getServer()).setDirty();
    }

    static long shoreKey(CampaignWorldData.Team team){
        return net.minecraft.world.level.ChunkPos.asLong((int)Math.round(team.homeX),(int)Math.round(team.homeZ));
    }

    /** Pick two supported piles along the beach. Never fill water, fell trees, or replace an occupied block. */
    private static BlockPos placeOldPier(ServerLevel level,int x,int z){
        int sea=level.getSeaLevel();
        BlockPos home=new BlockPos(x,sea,z),best=null,other=null,brace=null;
        double bestScore=Double.POSITIVE_INFINITY;
        for(BlockPos candidate:BlockPos.spiralAround(home,14,Direction.EAST,Direction.SOUTH)){
            int dx=candidate.getX()-x,dz=candidate.getZ()-z;
            if(Math.max(Math.abs(dx),Math.abs(dz))<5)continue;
            BlockPos foot=pierFoot(level,candidate,home);
            if(foot==null)continue;
            for(Direction dir:java.util.List.of(Direction.EAST,Direction.SOUTH)){
                BlockPos end=pierFoot(level,foot.relative(dir,3),home),plank=pierFoot(level,foot.relative(dir),home);
                if(end==null || plank==null || Math.abs(end.getY()-foot.getY())>1 || plank.getY()!=foot.getY())continue;
                double score=(foot.getY()-sea)*20+Math.abs(dx)+Math.abs(dz);
                for(Direction side:Direction.Plane.HORIZONTAL){
                    BlockPos water=foot.relative(side,3).atY(sea);
                    if(!level.getFluidState(water).isEmpty()){score-=50;break;}
                }
                if(score<bestScore){bestScore=score;best=foot;other=end;brace=plank;}
            }
        }
        // On a fully built-up shore the loose rope can still appear at an accessible point.
        if(best==null)return home;
        level.setBlock(best,Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),3);
        level.setBlock(other,Blocks.DARK_OAK_LOG.defaultBlockState(),3);
        level.setBlock(brace,Blocks.DARK_OAK_SLAB.defaultBlockState(),3);
        return best;
    }

    private static BlockPos pierFoot(ServerLevel level,BlockPos column,BlockPos home){
        if(Math.max(Math.abs(column.getX()-home.getX()),Math.abs(column.getZ()-home.getZ()))<5)return null;
        BlockPos p=levelTop(level,column);
        var ground=level.getBlockState(p.below());
        if(p.getY()<level.getSeaLevel() || p.getY()>level.getSeaLevel()+8
            || !(ground.is(Blocks.SAND) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.DIRT))
            || !level.isEmptyBlock(p) || !level.isEmptyBlock(p.above()))return null;
        return p;
    }

    private static void retireOldCamp(ServerLevel level,int x,int z){
        BlockPos first=oldFixture(level,x-5,z-2,Blocks.LANTERN),second=oldFixture(level,x+5,z+2,Blocks.LANTERN);
        BlockPos barrel=oldFixture(level,x-3,z+4,Blocks.BARREL);
        if(first==null || second==null || barrel==null || !oldLamp(level,first) || !oldLamp(level,second))return;
        BlockPos seat=barrel.east();
        if(!level.getBlockState(seat).equals(OceanMaterials.ASTRAL_SLAB.get().defaultBlockState())
            || !level.isEmptyBlock(seat.above()))return;
        if(!(level.getBlockEntity(barrel) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity storage))return;
        var contents=storage.saveWithoutMetadata();
        if(contents.getAllKeys().stream().anyMatch(key->!key.equals("Items")) || !storage.isEmpty())return;
        // Don't erase terrain or infer ownership of later builds. Only the six matching fixture blocks are retired.
        for(BlockPos piece:java.util.List.of(first,second,first.below(),second.below(),barrel,seat))
            level.removeBlock(piece,false);
    }

    private static BlockPos oldFixture(ServerLevel level,int x,int z,Block block){
        BlockPos top=levelTop(level,new BlockPos(x,level.getSeaLevel(),z));
        for(int dy=2;dy>=-2;dy--){
            BlockPos pos=top.above(dy);
            if(level.getBlockState(pos).equals(block.defaultBlockState()) && level.isEmptyBlock(pos.above()))return pos;
        }
        return null;
    }

    private static boolean oldLamp(ServerLevel level,BlockPos lamp){
        return level.getBlockState(lamp).equals(Blocks.LANTERN.defaultBlockState())
            && level.getBlockState(lamp.below()).equals(Blocks.DARK_OAK_FENCE.defaultBlockState());
    }

    private static int naturalGroundY(ServerLevel level,int x,int z,int fallback){
        BlockPos top=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(x,fallback,z)).below();
        if(top.getY()<=level.getMinBuildHeight())return fallback;
        return top.getY();
    }

    private static boolean isNaturalTerrain(BlockState state){
        return state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)||state.is(Blocks.COARSE_DIRT)
            ||state.is(Blocks.SAND)||state.is(Blocks.SANDSTONE)||state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY)
            ||state.is(Blocks.STONE)||state.is(Blocks.GRANITE)||state.is(Blocks.DIORITE)||state.is(Blocks.ANDESITE)
            ||state.is(Blocks.DEEPSLATE)||state.is(Blocks.TUFF)||state.canBeReplaced();
    }

    /** Removes only the former generated grid houses, streets and residents before the 7.3 city migration. */
    private static void clearLegacyCities(ServerLevel level,CampaignWorldData.Team team){
        CampaignWorldData data=CampaignWorldData.get(level.getServer());
        // A late legacy migration must never clear a current city already built by another crew at this entrance.
        for(int city=1;city<7;city++)if(data.hasCitySiteFlag(team,city,"built"))return;
        boolean legacy=team.flags.contains("cities_v2");for(int i=0;i<7;i++)legacy|=team.flags.contains("city:"+i);
        if(!legacy)return;
        int ground=level.getSeaLevel()+1;
        // The old port may have been settled by players. Never clear building plots on island zero.
        for(int city=1;city<7;city++){
            int cx=(int)Math.round(team.homeX)+OFFSETS[city][0],cz=(int)Math.round(team.homeZ)+OFFSETS[city][1];
            for(int hx:new int[]{-48,-24,0,24,48})for(int hz:new int[]{-46,-30,-14,14,30,46}){
                BlockPos base=new BlockPos(cx+hx,ground+1,cz+hz);
                for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)for(int y=0;y<=4;y++)level.setBlock(base.offset(x,y,z),Blocks.AIR.defaultBlockState(),3);
            }
            for(int x=-56;x<=56;x++)for(int z=-7;z<=7;z++)natural(level,new BlockPos(cx+x,ground,cz+z),Blocks.GRASS_BLOCK.defaultBlockState());
            for(int x=-52;x<=52;x+=26)for(int z:new int[]{-8,8})for(int y=1;y<=3;y++)
                level.setBlock(new BlockPos(cx+x,ground+y,cz+z),Blocks.AIR.defaultBlockState(),3);
        }
        AABB area=new AABB(team.homeX-720,level.getMinBuildHeight(),team.homeZ-720,team.homeX+720,level.getMaxBuildHeight(),team.homeZ+720);
        for(Villager villager:level.getEntitiesOfClass(Villager.class,area,v->v.getTags().contains("rivercraft_city_resident")
            &&v.getTags().contains("rivercraft_team:"+team.id)))villager.discard();
    }

    private static void natural(ServerLevel level,BlockPos pos,BlockState state){
        BlockState current=level.getBlockState(pos);
        if(current.is(ForgottenOcean.GATE.get()))return;
        if(current.isAir()||!current.getFluidState().isEmpty()||current.is(Blocks.STONE_BRICKS)||isNaturalTerrain(current))
            level.setBlock(pos,state,3);
    }
}

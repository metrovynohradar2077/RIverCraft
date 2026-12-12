package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Block-space plans shared by the model, walking surfaces and interaction points. */
final class ShipDeck {
    // The entity origin sits .52 blocks below the water surface. Even the lowest
    // visible hull course and both walkable decks therefore remain above water.
    static final double WATERLINE = ShipGeometry.PHYSICS_HEIGHT*.65;
    static final double FLOOR = .86;
    static final double HOLD_FLOOR = 1.09;
    static final double HOLD_CEILING = 3.20;
    static final double ROOF = 3.36+2.55;
    static final double CABIN_WALL_TOP = ROOF-.25;
    static final double HULL_BOTTOM = WATERLINE+.02;
    static final double HULL_MID = .88;
    static final double HULL_TOP = 1.18;
    static final double HATCH_HALF_WIDTH=.66,HATCH_AFT=-1.18,HATCH_FORE=.02;
    static final double BOARD_TOLERANCE = .23;
    // A tier-IV vessel extends twenty blocks fore and aft of its entity center.
    static final double SEARCH_REACH = 23;
    static final double DECK_SEARCH_HEIGHT = 13.5;
    static final int WOOD=0, PLANKS=1, BRONZE=2, CANVAS=3, GOLD=4, GLASS=5, IRON=6, TEAL=7;
    private static final Plan[] PLANS={build(1),build(2),build(3),build(4)};

    enum Station {
        HELM, BENCH, HOLD, RACK, CABIN_CHEST, SEAT_2, SEAT_3, SEAT_4, SEAT_5, BOARD_PORT, BOARD_STARBOARD,
        BED, GALLEY, CHART, JOURNAL, REPAIR, SONAR, WELL, WORKBENCH, BED_2, BED_3, BED_4, HATCH,
        CABINET, CABINET_2, MESS_SEAT_1, MESS_SEAT_2, MESS_SEAT_3, MESS_SEAT_4, CROWS_NEST;
        int seat(){return switch(this){
            case HELM->0;case BENCH->1;case SEAT_2->2;case SEAT_3->3;case SEAT_4->4;case SEAT_5->5;default->-1;
        };}
        int bedIndex(){return switch(this){case BED->0;case BED_2->1;case BED_3->2;case BED_4->3;default->-1;};}
        int messSeatIndex(){return switch(this){case MESS_SEAT_1->0;case MESS_SEAT_2->1;case MESS_SEAT_3->2;case MESS_SEAT_4->3;default->-1;};}
        int boardingSide(){return this==BOARD_PORT?-1:this==BOARD_STARBOARD?1:0;}
        ShipCabinMenu.Page page() { return switch (this) {
            case GALLEY -> ShipCabinMenu.Page.GALLEY;
            case CHART -> ShipCabinMenu.Page.CHART;
            case JOURNAL -> ShipCabinMenu.Page.JOURNAL;
            case REPAIR -> ShipCabinMenu.Page.REPAIR;
            case SONAR -> ShipCabinMenu.Page.SONAR;
            case WELL -> ShipCabinMenu.Page.WELL;
            case CABINET, CABINET_2 -> ShipCabinMenu.Page.CABINET;
            default -> null;
        }; }
        boolean available(Plan plan,int tier){
            return (seat()<0 || seat()<plan.seats().size()) && (this!=RACK || tier>1)
                && switch(this) {
                    case CABIN_CHEST, BED, BED_2, BED_3, BED_4, GALLEY, JOURNAL, HATCH, MESS_SEAT_1, MESS_SEAT_2, CROWS_NEST -> tier >= 3;
                    case CABINET_2, MESS_SEAT_3, MESS_SEAT_4 -> tier == 4;
                    case CHART, REPAIR, SONAR, WELL, WORKBENCH, CABINET -> tier >= 2;
                    default -> true;
                };
        }
    }
    enum SurfaceType { FLOOR, WALL, BULWARK, FURNITURE, STAIRS }
    record CollisionPart(String name,SurfaceType type,AABB bounds){
        boolean walkable(){return type==SurfaceType.FLOOR || type==SurfaceType.STAIRS;}
    }
    record Piece(AABB bounds,int material){}
    record Plan(int tier,double halfWidth,double halfLength,double mastZ,double mastTop,
                List<Vec3> seats,List<Piece> solid,List<AABB> surfaces,List<AABB> stations,
                List<AABB> cabinShell,List<AABB> sternStructure,List<AABB> crowsNestFloors,ShipHold.Layout interior,List<AABB> footprint,
                List<Piece> structure,List<AABB> sonar,List<AABB> well,List<AABB> collisionBounds,
                java.util.Set<AABB> collisionDecks,List<CollisionPart> collisionParts,
                List<CollisionPart> sonarParts,List<CollisionPart> wellParts) {
        double bottom(){return tier>=3?HULL_BOTTOM:-.22;}
        List<AABB> hullCourses(AABB floor){return tier>=3?List.of():smallHullCourses(floor);}
        boolean walkway(AABB bounds){
            return (bounds.maxY==floor(tier) || tier>=3 && bounds.maxY==HOLD_FLOOR
                || cabinShell.contains(bounds) && bounds.maxY==ROOF || sternStructure.contains(bounds)
                || crowsNestFloors.contains(bounds))
                && surfaces.contains(bounds);
        }
        AABB furniture(Station station){
            var zone=stations.get(station.ordinal());
            return switch(station){
                case HOLD,CABIN_CHEST->zone.deflate(.03);
                case BED,BED_2,BED_3,BED_4->zone.deflate(.025);
                case GALLEY,RACK,CHART,JOURNAL,REPAIR,WORKBENCH,CABINET,CABINET_2->zone.deflate(.035);
                default->zone;
            };
        }
        Vec3 helm(){return seats.get(0);}
        Vec3 bench(){return seats.get(1);}
        AABB berth(int index){return furniture(switch(index){case 0->Station.BED;case 1->Station.BED_2;case 2->Station.BED_3;default->Station.BED_4;});}
        Vec3 boarding(int side){return new Vec3(side*(halfWidth-.62),floor(tier)+.025,0);}
        List<Vec3> dismount(Vec3 seat){
            double y=floor(tier)+.025;
            double inward=seat.x-Math.copySign(.78,seat.x);
            return List.of(new Vec3(inward,y,seat.z),new Vec3(seat.x,y,seat.z-.78),
                new Vec3(seat.x,y,seat.z+.78),new Vec3(seat.x+Math.copySign(.78,seat.x),y,seat.z),
                new Vec3(inward,y,seat.z-.56),new Vec3(inward,y,seat.z+.56));
        }
        double support(double x,double y,double z){
            for(var area:surfaces){
                if(x>=area.minX && x<=area.maxX && z>=area.minZ && z<=area.maxZ
                    && Math.abs(y-area.maxY)<=BOARD_TOLERANCE)return area.maxY;
            }
            return Double.NaN;
        }
        double support(Pose pose,AABB feet,double footY,double below,double above){
            double best=Double.NaN;
            for(var area:surfaces){
                double y=pose.origin().y+area.maxY;
                if(y>=footY-below && y<=footY+above && pose.overlaps(area,feet)
                    && (Double.isNaN(best)||y>best))best=y;
            }
            return best;
        }
    }
    record Pose(Vec3 origin,float yaw) {
        Vec3 world(Vec3 local){return rotate(local,-yaw).add(origin);}
        Vec3 local(Vec3 world){return rotate(world.subtract(origin),yaw);}
        private static Vec3 rotate(Vec3 point,float yaw){
            double radians=Math.toRadians(yaw),cos=Math.cos(radians),sin=Math.sin(radians);
            return new Vec3(point.x*cos+point.z*sin,point.y,point.z*cos-point.x*sin);
        }
        boolean overlaps(AABB a,AABB world){return overlaps(a,new Pose(Vec3.ZERO,0),world);}
        boolean overlaps(AABB a,Pose other,AABB b){
            var delta=world(a.getCenter()).subtract(other.world(b.getCenter()));
            var ax=world(new Vec3(1,0,0)).subtract(origin);
            var az=world(new Vec3(0,0,1)).subtract(origin);
            var bx=other.world(new Vec3(1,0,0)).subtract(other.origin);
            var bz=other.world(new Vec3(0,0,1)).subtract(other.origin);
            var axes=new Vec3[]{ax,az,bx,bz};
            for(var axis:axes){
                double radius=(a.getXsize()*Math.abs(axis.dot(ax))+a.getZsize()*Math.abs(axis.dot(az))
                    +b.getXsize()*Math.abs(axis.dot(bx))+b.getZsize()*Math.abs(axis.dot(bz)))*.5;
                if(Math.abs(delta.dot(axis))>=radius-1e-7)return false;
            }
            return true;
        }
    }

    private ShipDeck(){}
    static Plan plan(int tier){return PLANS[tier-1];}
    static double floor(int tier){return tier>=3?3.36:FLOOR;}
    private static AABB box(double x,double y,double z,double xx,double yy,double zz){return new AABB(x,y,z,xx,yy,zz);}
    private static double halfLength(int tier){return switch(tier){case 1->2.5;case 2->4.5;case 3->15;default->20;};}
    static double cabinShift(int tier){return tier<3?0:8.5-plan(tier).halfLength;}
    private static double cabinShift(int tier,double halfLength){return tier<3?0:8.5-halfLength;}
    static double lowerLandingZ(int tier){return HATCH_FORE+.52;}
    static double upperLandingZ(int tier){return HATCH_FORE+.52;}
    static double crowsNestY(int tier){return tier==4?10.49:tier==3?8.44:Double.NaN;}
    static double crowsNestTop(int tier){return tier>=3?crowsNestY(tier)+.12:Double.NaN;}
    static double[] hullStationsZ(int tier){
        double l=halfLength(tier);
        return new double[]{-l,-l*.82,-l*.54,-.60,.60,l*.49,l*.82,l};
    }
    static double[] hullBeams(int tier){
        double w=tier+.5;
        return new double[]{w*.67,w*.88,w,w,w,w*.75,w*.46};
    }
    static double sectionBeam(int tier,double z){
        double[] stations=hullStationsZ(tier),beams=hullBeams(tier);
        for(int i=0;i<beams.length;i++)if(z<=stations[i+1]+1e-9)return beams[i];
        return beams[beams.length-1];
    }
    static double innerHullX(int tier,double z){return sectionBeam(tier,z)-.18;}
    private static List<AABB> smallHullCourses(AABB floor){
        return List.of(box(floor.minX+.08,.22,floor.minZ,floor.maxX-.08,.54,floor.maxZ),
            box(floor.minX+.25,-.22,floor.minZ,floor.maxX-.25,.22,floor.maxZ));
    }
    static List<Double> cannonZ(int tier){
        return switch(tier){case 3->List.of(-3.4,5.4);case 4->List.of(-7.5,-1.5,4.5,10.5);default->List.of();};
    }
    private static List<AABB> floorSections(int tier,AABB floor){
        double left=-HATCH_HALF_WIDTH,right=HATCH_HALF_WIDTH;
        if(tier<3 || floor.maxZ<=HATCH_AFT || floor.minZ>=HATCH_FORE)return List.of(floor);
        var sections=new ArrayList<AABB>(4);
        sections.add(box(floor.minX,floor.minY,floor.minZ,left,floor.maxY,floor.maxZ));
        sections.add(box(right,floor.minY,floor.minZ,floor.maxX,floor.maxY,floor.maxZ));
        if(floor.minZ<HATCH_AFT)sections.add(box(left,floor.minY,floor.minZ,right,floor.maxY,HATCH_AFT));
        if(floor.maxZ>HATCH_FORE)sections.add(box(left,floor.minY,HATCH_FORE,right,floor.maxY,floor.maxZ));
        return sections;
    }
    private static void bulwark(List<Piece> solid,int tier,double x,double z,double end,double deck){
        if(tier<3){
            solid.add(new Piece(box(x,FLOOR,z,x+.18,FLOOR+.89,end),WOOD));
            return;
        }
        // The top handrail spans gunports. Its supports and lower planking leave the barrels visible.
        solid.add(new Piece(box(x-.025,deck+.82,z,x+.205,deck+.93,end),BRONZE));
        double cursor=z;
        for(double cannon:cannonZ(tier)){
            double start=Math.max(z,cannon-.46),finish=Math.min(end,cannon+.46);
            if(start>=finish)continue;
            if(start>cursor)solid.add(new Piece(box(x,deck,cursor,x+.18,deck+.82,start),WOOD));
            solid.add(new Piece(box(x,deck,start,x+.18,deck+.26,finish),WOOD));
            cursor=Math.max(cursor,finish);
        }
        if(cursor<end)solid.add(new Piece(box(x,deck,cursor,x+.18,deck+.82,end),WOOD));
    }
    private static Plan build(int tier){
        double w=tier+.5, l=halfLength(tier), shift=cabinShift(tier,l), deck=floor(tier);
        double mast=tier>=3?1.25:.63, mastTop=tier==4?13.80:tier==3?10.60:tier==2?6.60:5.25;
        // Leave standing room between the cabin lintel and the aft edge of the captain's seat.
        double helmZ=tier>=3?-2.23+shift:-l*.58;
        var helm=new Vec3(0,deck+.46,helmZ);
        var seats=new ArrayList<Vec3>();
        seats.add(helm);
        // Every deck chair sits flush against a continuous bulwark section with zero step crossings or station overlaps.
        if(tier==1){
            seats.add(new Vec3(.98,deck+.46,.90));
        }else if(tier==2){
            seats.add(new Vec3(1.96,deck+.46,-1.80));
            seats.add(new Vec3(-1.96,deck+.46,-1.80));
            seats.add(new Vec3(1.35,deck+.46,2.86));
        }else if(tier==3){
            seats.add(new Vec3(2.94,deck+.46,-7.25));
            seats.add(new Vec3(-2.94,deck+.46,-7.25));
            seats.add(new Vec3(2.94,deck+.46,2.25));
            seats.add(new Vec3(-2.94,deck+.46,2.25));
            seats.add(new Vec3(-2.52,deck+.46,-8.66));
        }else{
            seats.add(new Vec3(3.94,deck+.46,-9.80));
            seats.add(new Vec3(-3.94,deck+.46,-9.80));
            seats.add(new Vec3(3.94,deck+.46,2.25));
            seats.add(new Vec3(-3.94,deck+.46,2.25));
            seats.add(new Vec3(-3.40,deck+.46,-12.28));
        }
        var solid=new ArrayList<Piece>();
        var rawCollision=new ArrayList<CollisionPart>();
        var floors=new ArrayList<AABB>();
        var cabinShell=new ArrayList<AABB>();
        var sternStructure=new ArrayList<AABB>();
        var crowsNestFloors=new ArrayList<AABB>();
        var interior=ShipHold.build(tier);
        var footprint=new ArrayList<AABB>();
        double bulwarkTop=deck+(tier>=3?.93:.89);
        double[] stationsZ=hullStationsZ(tier);
        double[] beam=hullBeams(tier);
        double stepThick=tier>=3?.14:.08;
        for(int i=0;i<beam.length;i++){
            double z=stationsZ[i], end=stationsZ[i+1], b=beam[i];
            double sternZ=i==0?-l+.18:z;
            double bowZ=i==beam.length-1?l-.18:end;
            var footprintBox=box(-b,tier>=3?HOLD_CEILING:.54,z,b,deck,end);
            footprint.add(footprintBox);
            // Tier 3-4 decks sit flush inside outer hull walls & transoms (except amidships boarding sill i==3) to prevent exterior z-fighting.
            var floor=tier>=3 && i!=3
                ?box(-b+.18,HOLD_CEILING,sternZ,b-.18,deck,bowZ)
                :box(-b,tier>=3?HOLD_CEILING:.54,z,b,deck,end);
            for(var section:floorSections(tier,floor)){
                floors.add(section);
                solid.add(new Piece(section,PLANKS));
                rawCollision.add(new CollisionPart("upper_deck",SurfaceType.FLOOR,section));
            }
            if(tier>=3){
                var lower=box(-b+.18,HOLD_FLOOR-.14,sternZ,b-.18,HOLD_FLOOR,bowZ);
                floors.add(lower);
                solid.add(new Piece(lower,PLANKS));
                rawCollision.add(new CollisionPart("lower_deck",SurfaceType.FLOOR,lower));
                // Single flush bottom hull course sealing the entire inner beam down to HULL_BOTTOM with zero underside slits.
                var bottomHull=box(-b+.18,HULL_BOTTOM,sternZ,b-.18,lower.minY,bowZ);
                solid.add(new Piece(bottomHull,WOOD));
                rawCollision.add(new CollisionPart("lower_hull",SurfaceType.WALL,box(-b+.18,HULL_BOTTOM,z,b-.18,lower.minY,end)));
            }
            for(int side:new int[]{-1,1}){
                double x=side<0?-b:b-.18;
                String sideName=side<0?"port":"starboard";
                if(tier>=3){
                    double wallTop=i==3?HOLD_CEILING:deck;
                    var hullWall=box(x,HULL_BOTTOM,z,x+.18,wallTop,end);
                    solid.add(new Piece(hullWall,WOOD));
                    rawCollision.add(new CollisionPart(sideName+"_hull_wall",SurfaceType.WALL,hullWall));
                }
                // The amidships gap remains above the sealed lower hull for boarding.
                if(i!=3){
                    bulwark(solid,tier,x,z,end,deck);
                    // Physical bulwark is one flush wall without inward handrail overhangs or low gunport step traps.
                    rawCollision.add(new CollisionPart(sideName+"_bulwark",SurfaceType.BULWARK,box(x,deck,z,x+.18,bulwarkTop,end)));
                }
                if(i>0 && i!=3 && i!=4 && Math.abs(beam[i-1]-b)>.01){
                    double narrow=Math.min(beam[i-1],b), wide=Math.max(beam[i-1],b);
                    double innerTie=tier>=3?stepThick:0;
                    double sx0=side>0?narrow-innerTie:-wide+.18;
                    double sx1=side>0?wide-.18:-narrow+innerTie;
                    if(sx1-sx0<=1e-4)continue;
                    double sz0=b>beam[i-1]?z:z-stepThick;
                    double sz1=b>beam[i-1]?z+stepThick:z;
                    if(tier>=3){
                        solid.add(new Piece(box(sx0,HOLD_FLOOR,sz0,sx1,HOLD_CEILING,sz1),WOOD));
                        rawCollision.add(new CollisionPart("hull_step_wall",SurfaceType.WALL,box(sx0,HOLD_FLOOR,sz0,sx1,HOLD_CEILING,sz1)));
                        solid.add(new Piece(box(sx0,deck,sz0,sx1,deck+.82,sz1),WOOD));
                        // Trim bronze cap away from the side rail overhang (.025) so corners meet cleanly without z-fighting.
                        double cx0=side>0?sx0:sx0+.025;
                        double cx1=side>0?sx1-.025:sx1;
                        if(cx1>cx0)solid.add(new Piece(box(cx0,deck+.82,sz0,cx1,deck+.93,sz1),BRONZE));
                    }else{
                        solid.add(new Piece(box(sx0,deck,sz0,sx1,deck+.89,sz1),WOOD));
                    }
                    rawCollision.add(new CollisionPart("hull_step_bulwark",SurfaceType.BULWARK,box(sx0,deck,sz0,sx1,bulwarkTop,sz1)));
                }
            }
        }
        // Stern and bow transoms sit strictly between the port and starboard hull walls/bulwarks with zero corner overlap.
        double sternInner=beam[0]-.18;
        if(tier>=3){
            solid.add(new Piece(box(-sternInner,HULL_BOTTOM,-l,sternInner,deck,-l+.18),WOOD));
            rawCollision.add(new CollisionPart("stern_hull_wall",SurfaceType.WALL,box(-sternInner,HOLD_FLOOR-.14,-l,sternInner,deck,-l+.18)));
            solid.add(new Piece(box(-sternInner,deck,-l,sternInner,deck+.82,-l+.18),WOOD));
            solid.add(new Piece(box(-sternInner+.025,deck+.82,-l,sternInner-.025,deck+.93,-l+.18),BRONZE));
        }else{
            solid.add(new Piece(box(-sternInner,deck,-l,sternInner,deck+.89,-l+.18),WOOD));
        }
        rawCollision.add(new CollisionPart("stern_bulwark",SurfaceType.BULWARK,box(-sternInner,deck,-l,sternInner,bulwarkTop,-l+.18)));
        double bowInner=beam[beam.length-1]-.18;
        if(tier>=3){
            solid.add(new Piece(box(-bowInner,HULL_BOTTOM,l-.18,bowInner,deck,l),WOOD));
            rawCollision.add(new CollisionPart("bow_hull_wall",SurfaceType.WALL,box(-bowInner,HOLD_FLOOR-.14,l-.18,bowInner,deck,l)));
            solid.add(new Piece(box(-bowInner,deck,l-.18,bowInner,deck+.82,l),WOOD));
            solid.add(new Piece(box(-bowInner+.025,deck+.82,l-.18,bowInner-.025,deck+.93,l),BRONZE));
        }else{
            solid.add(new Piece(box(-bowInner,deck,l-.18,bowInner,deck+.89,l),WOOD));
        }
        rawCollision.add(new CollisionPart("bow_bulwark",SurfaceType.BULWARK,box(-bowInner,deck,l-.18,bowInner,bulwarkTop,l)));
        if(tier>=2){
            var mainMast=box(-.12,deck,mast-.12,.12,mastTop,mast+.12);
            solid.add(new Piece(mainMast,WOOD));
            rawCollision.add(new CollisionPart("main_mast",SurfaceType.WALL,mainMast));
        }
        if(tier==3){
            var aftMast=box(-.12,deck,-5.92,.12,9.30,-5.68);
            solid.add(new Piece(aftMast,WOOD));
            rawCollision.add(new CollisionPart("aft_mast",SurfaceType.WALL,aftMast));
            // Seal the 0.105-block stern crevice between the cabin side walls (±2.06) and stern bulwarks (±2.165).
            for(int side:new int[]{-1,1}){
                double x0=side<0?-sternInner:2.06, x1=side<0?-2.06:sternInner;
                solid.add(new Piece(box(x0,deck,-l+.18,x1,deck+.82,stationsZ[1]),WOOD));
            }
        }
        if(tier==4){
            var foreMast=box(-.13,deck,l*.56-.13,.13,11.20,l*.56+.13);
            var aftMast=box(-.12,deck,-l*.42-.12,.12,10.50,-l*.42+.12);
            solid.add(new Piece(foreMast,WOOD));
            solid.add(new Piece(aftMast,WOOD));
            rawCollision.add(new CollisionPart("fore_mast",SurfaceType.WALL,foreMast));
            rawCollision.add(new CollisionPart("aft_mast",SurfaceType.WALL,aftMast));
            // Quarterdeck rests seamlessly above the cabin roof (ROOF+.005) and flush with the stern transom (-l).
            var quarterdeck=box(-2.92,ROOF+.005,-l,2.92,ROOF+.31,-l+3.43);
            sternStructure.add(quarterdeck);
            floors.add(quarterdeck);
            rawCollision.add(new CollisionPart("quarterdeck",SurfaceType.FLOOR,quarterdeck));
            // Grounded wooden support columns beneath the outboard quarterdeck overhang (clear of handrail lip & starboard stairs).
            double qPostOuter=sternInner-.025;
            for(int side:new int[]{-1,1}){
                double px0=side<0?-qPostOuter:qPostOuter-.18, px1=side<0?-qPostOuter+.18:qPostOuter;
                var aftPost=box(px0,deck,-l+.18,px1,ROOF+.005,-l+.40);
                solid.add(new Piece(aftPost,WOOD));
                rawCollision.add(new CollisionPart("quarterdeck_post",SurfaceType.WALL,aftPost));
            }
            var portForePost=box(-qPostOuter,deck,-l+3.18,-qPostOuter+.18,ROOF+.005,-l+3.40);
            solid.add(new Piece(portForePost,WOOD));
            rawCollision.add(new CollisionPart("quarterdeck_post",SurfaceType.WALL,portForePost));
            for(int i=0;i<7;i++){
                double z=quarterdeck.maxZ+(6-i)*.42;
                // Keep stairs cleanly between the cabin roof edge (2.20) and the stern bronze handrail inner lip (2.81).
                var tread=box(2.205,deck,z,2.81,deck+(quarterdeck.maxY-deck)*(i+1)/7,z+.42);
                sternStructure.add(tread);
                floors.add(tread);
                rawCollision.add(new CollisionPart("stern_stairs",SurfaceType.STAIRS,tread));
            }
            for(var part:sternStructure)solid.add(new Piece(part,PLANKS));
        }
        if(tier>=3){
            // Walkable crow's nest lookout platform with a real open lubber's hole hatch (0.72 x 0.64) around the mast ladder.
            double nestY=crowsNestY(tier), nestTop=crowsNestTop(tier);
            int railCap=tier==4?GOLD:BRONZE;
            for(var part:List.of(
                box(-1.22,nestY,mast-1.74,1.22,nestTop,mast-.76),
                box(-1.22,nestY,mast-.76,-.36,nestTop,mast+.22),
                box(.36,nestY,mast-.76,1.22,nestTop,mast+.22),
                box(-.36,nestY,mast-.12,-.12,nestTop,mast+.22),
                box(.12,nestY,mast-.12,.36,nestTop,mast+.22),
                box(-.12,nestY,mast+.12,.12,nestTop,mast+.22)
            )){
                solid.add(new Piece(part,PLANKS));
                floors.add(part);
                crowsNestFloors.add(part);
                rawCollision.add(new CollisionPart("crows_nest_floor",SurfaceType.FLOOR,part));
            }
            for(var rim:List.of(
                box(-.41,nestTop,mast-.81,.41,nestTop+.08,mast-.76),
                box(-.41,nestTop,mast-.76,-.36,nestTop+.08,mast-.12),
                box(.36,nestTop,mast-.76,.41,nestTop+.08,mast-.12)
            )){
                solid.add(new Piece(rim,railCap));
            }
            for(var rail:List.of(
                box(-1.22,nestTop,mast-1.74,1.22,nestTop+.72,mast-1.64),
                box(-1.22,nestTop,mast+.12,1.22,nestTop+.72,mast+.22),
                box(-1.22,nestTop,mast-1.64,-1.12,nestTop+.72,mast+.12),
                box(1.12,nestTop,mast-1.64,1.22,nestTop+.72,mast+.12)
            )){
                solid.add(new Piece(rail,WOOD));
                solid.add(new Piece(box(rail.minX,nestTop+.72,rail.minZ,rail.maxX,nestTop+.80,rail.maxZ),railCap));
                rawCollision.add(new CollisionPart("crows_nest_rail",SurfaceType.BULWARK,
                    box(rail.minX,nestTop,rail.minZ,rail.maxX,nestTop+.80,rail.maxZ)));
            }
        }
        if(tier>=3){
            solid.addAll(interior.solid());
            rawCollision.addAll(interior.collisionParts());
            var hatchAft=box(-HATCH_HALF_WIDTH-.09,deck,HATCH_AFT-.09,HATCH_HALF_WIDTH+.09,deck+.16,HATCH_AFT);
            solid.add(new Piece(hatchAft,BRONZE));
            rawCollision.add(new CollisionPart("hatch_rim",SurfaceType.BULWARK,hatchAft));
            for(int side:new int[]{-1,1}){
                double x=side*(HATCH_HALF_WIDTH+.045);
                var hatchSide=box(x-.045,deck,HATCH_AFT,x+.045,deck+.18,HATCH_FORE);
                solid.add(new Piece(hatchSide,BRONZE));
                rawCollision.add(new CollisionPart("hatch_rim",SurfaceType.BULWARK,hatchSide));
            }
        }
        if(tier>=3){
            // Extend cabin aft bulkhead flush against the stern transom (-l+.18) to eliminate the dead space behind the cabin.
            double aft=-l+.18, door=-3.65+shift, wall=2.06;
            cabinShell.add(box(-wall,deck,aft,wall,CABIN_WALL_TOP,aft+.18));
            cabinShell.add(box(-wall,deck,aft+.18,-wall+.18,CABIN_WALL_TOP,door));
            cabinShell.add(box(wall-.18,deck,aft+.18,wall,CABIN_WALL_TOP,door));
            cabinShell.add(box(-wall+.18,deck,door-.18,-.72,CABIN_WALL_TOP,door));
            cabinShell.add(box(.72,deck,door-.18,wall-.18,CABIN_WALL_TOP,door));
            cabinShell.add(box(-.72,deck+2.19,door-.18,.72,CABIN_WALL_TOP,door));
            var roof=box(-wall-.14,CABIN_WALL_TOP,-l,wall+.14,ROOF,door+.13);
            cabinShell.add(roof);
            for(var part:cabinShell){
                solid.add(new Piece(part,part.minY==deck+2.19?BRONZE:WOOD));
                if(part.equals(roof))rawCollision.add(new CollisionPart("cabin_roof",SurfaceType.FLOOR,part));
                else rawCollision.add(new CollisionPart(part.minY==deck+2.19?"cabin_lintel":"cabin_wall",SurfaceType.WALL,part));
            }
            floors.add(roof);
        }

        double holdX=tier==1?0:-1.27;
        double holdZ=tier==1?2.02:-.93;
        double chestWidth=tier==1?.34:.38,chestDepth=tier==1?.27:.37;
        var helmBox=box(-.40,deck+.61,helmZ+.40,.40,deck+1.47,helmZ+.67);
        var wheel=helmBox.getCenter();
        // Rendered via Blockbench Model.SHIP_WHEEL & Model.CAPTAINS_CHAIR; physical collisions stay identical to 7.2.7.2.
        rawCollision.add(new CollisionPart("helm_post",SurfaceType.FURNITURE,box(-.18,deck,wheel.z-.16,.18,wheel.y+.11,wheel.z+.16)));
        var captainSeat=box(-.28,helm.y-.09,helmZ-.26,.28,helm.y,helmZ+.23);
        rawCollision.add(new CollisionPart("captain_seat",SurfaceType.FURNITURE,box(-.28,deck,helmZ-.26,.28,helm.y,helmZ+.23)));
        floors.add(captainSeat);
        var holdBox=tier>=3?interior.chests().get(0)
            :box(holdX-chestWidth,deck,holdZ-chestDepth,holdX+chestWidth,deck+.64,holdZ+chestDepth);
        var rack=box(tier>=3?1.12:-w+.19,deck,tier>=3?-6.62+shift:1.45,
            tier>=3?1.88:-w+.74,deck+(tier>=3?1.10:1.02),tier>=3?-5.94+shift:2.12);
        var cabinChest=tier>=3?interior.chests().get(1):holdBox;
        var hatch=box(-.55,HOLD_FLOOR,HATCH_AFT+.035,.55,deck+.12,HATCH_AFT+.19);
        var galley = tier>=3?interior.galley():holdBox;
        var chart = tier >= 3 ? box(-1.00,deck,-8.12+shift,1.00,deck+.94,-7.16+shift)
            : box(-1.90,deck,-3.58,-1.12,deck+.90,-2.92);
        var journal=box(-1.86,deck,-6.58+shift,-1.08,deck+.90,-5.96+shift);
        double repairZ=tier==4?shift-1.1:shift-2.48;
        var repair = tier == 4 ? box(3.00,deck,repairZ,3.72,deck+.86,repairZ+.64)
            : tier == 3 ? box(2.14,deck,repairZ,2.86,deck+.86,repairZ+.64)
            : box(1.12,deck,-3.58,1.90,deck+.86,-2.92);
        var crowsNestZone=tier>=3?box(-.34,deck,mast-.32,.34,crowsNestTop(tier)+1.40,mast-.16):holdBox;
        var sonar = tier == 2 ? box(w-.72,deck,.84,w-.23,deck+.88,1.36)
            : box(w-.72,deck,1.12,w-.23,deck+.88,1.64);
        var well = tier >= 3 ? box(-3.21,deck,3.58,-2.50,deck+.49,4.11)
            : box(-1.68,deck,2.65,-1.02,deck+.49,3.25);
        var workbench = tier >= 3 ? interior.workbench()
            : box(1.56,deck,1.50,2.30,deck+.90,2.18);
        var cabinet = tier >= 3 ? box(1.04,deck,-8.12+shift,1.86,deck+(tier==4?1.64:1.58),-7.50+shift)
            : box(-.54,deck,-4.30,.54,deck+1.30,-3.76);
        var cabinet2 = tier == 4 ? box(-1.86,deck,-8.12+shift,-1.04,deck+1.64,-7.50+shift) : cabinet;
        var seatBoxes=new ArrayList<AABB>();
        for(var seat:seats.subList(1,seats.size())){
            var benchBox=box(seat.x-.28,deck,seat.z-.24,seat.x+.28,seat.y,seat.z+.24);
            // Rendered via Blockbench Model.DECK_BENCH; footprint, seat height and collision stay identical.
            rawCollision.add(new CollisionPart("bench",SurfaceType.FURNITURE,benchBox));
            floors.add(benchBox);
            seatBoxes.add(benchBox.inflate(.035,.12,.035));
        }
        if(tier>1){
            // Rendered via Blockbench Model.REPAIR_BENCH; physical collision stays identical.
            rawCollision.add(new CollisionPart("repair_bench",SurfaceType.FURNITURE,repair));
        }
        var zones=new ArrayList<AABB>();
        for(var station:Station.values()){
            int index=station.seat();
            int side=station.boardingSide();
            zones.add(switch(station){
                case HELM->helmBox;
                case HOLD->holdBox.inflate(.03);
                case RACK->rack.inflate(.035);
                case CABIN_CHEST->cabinChest.inflate(.03);
                case BOARD_PORT,BOARD_STARBOARD->box(side*w-.35,deck-1.12,-.45,side*w+.34,deck+.26,.45);
                case BED,BED_2,BED_3,BED_4 -> tier>=3?interior.berths().get(station.bedIndex()).inflate(.025):holdBox;
                case HATCH -> hatch;
                case GALLEY -> galley.inflate(.035);
                case CHART -> chart.inflate(.035);
                case JOURNAL -> journal.inflate(.035);
                case REPAIR -> repair.inflate(.035);
                case SONAR -> sonar;
                case WELL -> well;
                case WORKBENCH -> workbench.inflate(.035);
                case CABINET -> cabinet.inflate(.035);
                case CABINET_2 -> cabinet2.inflate(.035);
                case CROWS_NEST -> crowsNestZone;
                case MESS_SEAT_1,MESS_SEAT_2,MESS_SEAT_3,MESS_SEAT_4 -> {
                    int ms=station.messSeatIndex();
                    yield ms<interior.messSeats().size()?interior.messSeats().get(ms).zone():holdBox;
                }
                default->index<seats.size()?seatBoxes.get(index-1):helmBox;
            });
        }
        var structure=List.copyOf(solid);
        if(tier<3)
            for(var floor:footprint)
                for(var course:smallHullCourses(floor)){
                    solid.add(new Piece(course,WOOD));
                    rawCollision.add(new CollisionPart("hull_course",SurfaceType.WALL,course));
                }
        addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.CHEST,"chest",holdBox);
        if(tier>1){
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.RACK,"rack",rack);
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.CHART,"chart_table",chart);
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.WORKBENCH,"workbench",workbench);
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.CABINET,"cabinet",cabinet);
        }
        if(tier==4){
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.CABINET,"cabinet",cabinet2);
        }
        if(tier>=3){
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.CHEST,"cabin_chest",cabinChest);
            for(var bed:interior.berths())addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.BED,"bed",bed);
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.GALLEY,"galley",galley);
            addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.JOURNAL,"journal_table",journal);
            for(var shelf:interior.shelves())addFurniture(solid,rawCollision,floors,tier,ShipFurnitureGeometry.Model.SHELVES,"shelves",shelf);
        }
        var mergedParts=ShipCollision.mergeParts(rawCollision);
        var collision=new ArrayList<AABB>(mergedParts.size());
        var decks=new java.util.HashSet<AABB>();
        for(var part:mergedParts){
            collision.add(part.bounds());
            if(part.walkable())decks.add(part.bounds());
        }
        var sonarBoxes=tier>1?ShipFurnitureGeometry.collision(tier,ShipFurnitureGeometry.Model.SONAR,sonar):List.<AABB>of();
        var wellBoxes=tier>1?ShipFurnitureGeometry.collision(tier,ShipFurnitureGeometry.Model.WELL,well):List.<AABB>of();
        var sonarParts=sonarBoxes.stream().map(b->new CollisionPart("sonar",SurfaceType.FURNITURE,b)).toList();
        var wellParts=wellBoxes.stream().map(b->new CollisionPart("fish_well",SurfaceType.FURNITURE,b)).toList();
        return new Plan(tier,w,l,mast,mastTop,List.copyOf(seats),List.copyOf(solid),List.copyOf(floors),List.copyOf(zones),
            List.copyOf(cabinShell),List.copyOf(sternStructure),List.copyOf(crowsNestFloors),interior,List.copyOf(footprint),structure,
            sonarBoxes,wellBoxes,List.copyOf(collision),java.util.Set.copyOf(decks),
            List.copyOf(mergedParts),sonarParts,wellParts);
    }

    private static void addFurniture(List<Piece> solid,List<CollisionPart> collision,List<AABB> floors,
                                     int tier,ShipFurnitureGeometry.Model model,String name,AABB bounds){
        for(var part:ShipFurnitureGeometry.collision(tier,model,bounds)){
            solid.add(new Piece(part,WOOD));
            collision.add(new CollisionPart(name,SurfaceType.FURNITURE,part));
            if(model!=ShipFurnitureGeometry.Model.SHELVES && part.getXsize()>.21 && part.getZsize()>.21)floors.add(part);
        }
    }
}

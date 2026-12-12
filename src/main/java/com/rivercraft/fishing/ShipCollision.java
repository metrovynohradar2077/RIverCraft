package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipCollision {
    private static final double SLICE=1d/16;
    private record Carried(FishingShip ship,Player player){}
    private static final ThreadLocal<Carried> CARRIED=new ThreadLocal<>();
    private ShipCollision(){}

    // Called by the Forge coremod at EntityGetter#getEntityCollisions.
    public static List<VoxelShape> append(List<VoxelShape> vanilla,EntityGetter getter,Entity mover,AABB area){
        if(!(getter instanceof Level level) || !OceanMaterials.ocean(level) || mover==null
            || mover instanceof FishingShip || mover instanceof net.minecraft.world.entity.item.ItemEntity
            || mover.isSpectator() || area.getSize()<1e-7
            || ShipMotion.isVanillaQuery(mover))return vanilla;
        ArrayList<VoxelShape> result=null;
        var carried=CARRIED.get();
        for(var ship:level.getEntitiesOfClass(FishingShip.class,search(area,ShipDeck.DECK_SEARCH_HEIGHT),FishingShip::isAlive)){
            if(mover.getVehicle()==ship || carried!=null && carried.player()==mover && carried.ship()==ship)continue;
            if(!ship.getBoundingBoxForCulling().intersects(area))continue;
            // Ignore sub-sole floor grazing (<=0.025 from 1/4096 packet/water rounding) during pose checks (canEnterPose).
            double floorGrace=mover instanceof Player && area.minY>=mover.getY()-1e-5?0.025:0;
            var shapes=deckShapes(ship,area,floorGrace);
            if(!shapes.isEmpty()){
                if(result==null)result=new ArrayList<>(vanilla);
                result.addAll(shapes);
            }
        }
        return result==null?vanilla:result;
    }

    // Carrying preserves local position. The ship's new pose must not block its own rider's
    // displacement, but blocks, other vessels and ordinary player movement still collide.
    static void carry(FishingShip ship,Player player,Vec3 delta){
        var previous=CARRIED.get();
        CARRIED.set(new Carried(ship,player));
        try{player.move(MoverType.SELF,delta);}
        finally{if(previous==null)CARRIED.remove();else CARRIED.set(previous);}
    }

    static List<VoxelShape> deckShapes(ShipDeck.Plan plan,ShipDeck.Pose pose,AABB area){
        var shapes=new ArrayList<VoxelShape>();
        collect(plan,pose,area,false,false,shapes,shapes);
        return shapes;
    }

    static List<VoxelShape> deckShapes(FishingShip ship,AABB area){
        return deckShapes(ship,area,0);
    }

    static List<VoxelShape> deckShapes(FishingShip ship,AABB area,double floorGrace){
        var shapes=new ArrayList<VoxelShape>();
        collect(ShipDeck.plan(ship.tier()),ship.deckPose(),area,ship.has(Ships.Rig.SONAR),ship.has(Ships.Rig.WELL),shapes,shapes,floorGrace);
        return shapes;
    }

    static List<ShipSweep.Part> sweepParts(Player player,AABB area){
        return sweepParts((Entity)player,area);
    }

    static List<ShipSweep.Part> sweepParts(Entity mover,AABB area){
        var parts=new ArrayList<ShipSweep.Part>();
        var carried=CARRIED.get();
        for(var ship:mover.level().getEntitiesOfClass(FishingShip.class,search(area,ShipDeck.DECK_SEARCH_HEIGHT),FishingShip::isAlive)){
            if(mover.getVehicle()==ship || carried!=null && carried.player()==mover && carried.ship()==ship)continue;
            if(!ship.getBoundingBoxForCulling().intersects(area))continue;
            var plan=ShipDeck.plan(ship.tier());
            var pose=ship.deckPose();
            var local=localArea(pose,area);
            for(var part:plan.collisionParts())
                if(part.bounds().intersects(local))parts.add(new ShipSweep.Part(pose,part.bounds(),part.name(),part.type()));
            if(ship.has(Ships.Rig.SONAR))for(var part:plan.sonarParts())
                if(part.bounds().intersects(local))parts.add(new ShipSweep.Part(pose,part.bounds(),part.name(),part.type()));
            if(ship.has(Ships.Rig.WELL))for(var part:plan.wellParts())
                if(part.bounds().intersects(local))parts.add(new ShipSweep.Part(pose,part.bounds(),part.name(),part.type()));
        }
        return parts;
    }

    static void collect(ShipDeck.Plan plan,ShipDeck.Pose pose,AABB area,boolean sonar,boolean well,
                        List<VoxelShape> obstacles,List<VoxelShape> decks){
        collect(plan,pose,area,sonar,well,obstacles,decks,0);
    }

    static void collect(ShipDeck.Plan plan,ShipDeck.Pose pose,AABB area,boolean sonar,boolean well,
                        List<VoxelShape> obstacles,List<VoxelShape> decks,double floorGrace){
        var local=localArea(pose,area);
        for(var bounds:plan.collisionBounds()){
            if(!bounds.intersects(local))continue;
            boolean isDeck=plan.collisionDecks().contains(bounds);
            if(floorGrace>0 && isDeck){
                double top=pose.origin().y+bounds.maxY;
                if(top-area.minY<=floorGrace)continue;
            }
            appendSlices(decks!=obstacles && isDeck?decks:obstacles,bounds,pose,area);
        }
        if(sonar)for(var b:plan.sonar())if(b.intersects(local))appendSlices(obstacles,b,pose,area);
        if(well)for(var b:plan.well())if(b.intersects(local))appendSlices(obstacles,b,pose,area);
    }

    private static AABB localArea(ShipDeck.Pose pose,AABB area){
        var center=pose.local(area.getCenter());
        double angle=Math.toRadians(pose.yaw()),c=Math.abs(Math.cos(angle)),s=Math.abs(Math.sin(angle));
        double rx=(c*area.getXsize()+s*area.getZsize())*.5,rz=(s*area.getXsize()+c*area.getZsize())*.5;
        return new AABB(center.x-rx,area.minY-pose.origin().y,center.z-rz,
            center.x+rx,area.maxY-pose.origin().y,center.z+rz).inflate(1e-7);
    }

    /** Merge only rectangular unions of identical surface type/name; no face moves and no gap is filled. */
    static ArrayList<ShipDeck.CollisionPart> mergeParts(List<ShipDeck.CollisionPart> source){
        var parts=new ArrayList<ShipDeck.CollisionPart>();
        for(var initial:source){
            var current=initial;
            for(int i=0;i<parts.size();i++){
                var next=parts.get(i);
                if(current.type()!=next.type() || !current.name().equals(next.name())
                    || !joinable(current.bounds(),next.bounds()))continue;
                current=new ShipDeck.CollisionPart(current.name(),current.type(),current.bounds().minmax(next.bounds()));
                parts.remove(i);
                i=-1;
            }
            parts.add(current);
        }
        return parts;
    }

    /** Merge only rectangular unions; no face moves and no gap is filled. */
    static ArrayList<AABB> merge(List<AABB> source){
        var boxes=new ArrayList<AABB>();
        for(var initial:source){
            var box=initial;
            for(int i=0;i<boxes.size();i++){
                var next=boxes.get(i);
                if(!joinable(box,next))continue;
                box=box.minmax(next);
                boxes.remove(i);
                i=-1;
            }
            boxes.add(box);
        }
        return boxes;
    }

    private static boolean joinable(AABB a,AABB b){
        boolean sameX=a.minX==b.minX && a.maxX==b.maxX;
        boolean sameY=a.minY==b.minY && a.maxY==b.maxY;
        boolean sameZ=a.minZ==b.minZ && a.maxZ==b.maxZ;
        return sameY && sameZ && a.minX<=b.maxX && b.minX<=a.maxX
            || sameX && sameZ && a.minY<=b.maxY && b.minY<=a.maxY
            || sameX && sameY && a.minZ<=b.maxZ && b.minZ<=a.maxZ;
    }

    static boolean terrainClear(FishingShip ship,ShipDeck.Pose pose){
        var plan=ShipDeck.plan(ship.tier());
        var origin=pose.origin();
        var footprint=ship.hullBounds(pose);
        var bounds=new AABB(footprint.minX,origin.y+plan.bottom(),footprint.minZ,footprint.maxX,
            origin.y+Math.max(2,plan.mastTop()),footprint.maxZ);
        var border=ship.level().getWorldBorder();
        if(bounds.minX<border.getMinX() || bounds.maxX>border.getMaxX()
            || bounds.minZ<border.getMinZ() || bounds.maxZ>border.getMaxZ())return false;
        for(var block:ship.level().getBlockCollisions(ship,bounds)){
            for(var aabb:block.toAabbs()){
                for(var piece:plan.solid()){
                    var solid=piece.bounds();
                    if(origin.y+solid.maxY>aabb.minY && origin.y+solid.minY<aabb.maxY && pose.overlaps(solid,aabb))return false;
                }
            }
        }
        return true;
    }

    /** Each strip is inscribed in the visible rectangle before adding its height. */
    static void appendSlices(List<VoxelShape> out,AABB local,ShipDeck.Pose pose,AABB area){
        double bottom=pose.origin().y+local.minY,top=pose.origin().y+local.maxY;
        if(top<area.minY-1e-7||bottom>area.maxY+1e-7)return;
        if(Math.abs(pose.yaw()%90)<1e-6){
            var a=pose.world(new Vec3(local.minX,local.minY,local.minZ));
            var b=pose.world(new Vec3(local.maxX,local.maxY,local.maxZ));
            var bounds=new AABB(a,b);
            if(bounds.intersects(area.inflate(1e-7)))out.add(Shapes.create(bounds));
            return;
        }
        Vec3[] corners={
            pose.world(new Vec3(local.minX,0,local.minZ)),pose.world(new Vec3(local.maxX,0,local.minZ)),
            pose.world(new Vec3(local.maxX,0,local.maxZ)),pose.world(new Vec3(local.minX,0,local.maxZ))
        };
        var longitudinal=local.getXsize()>=local.getZsize()
            ?corners[1].subtract(corners[0]):corners[3].subtract(corners[0]);
        boolean swap=Math.abs(longitudinal.x)>Math.abs(longitudinal.z);
        if(swap){
            // Slice along the long direction so a thin rotated railing cannot vanish between strips.
            for(int c=0;c<4;c++)corners[c]=new Vec3(corners[c].z,0,corners[c].x);
            area=new AABB(area.minZ,area.minY,area.minX,area.maxZ,area.maxY,area.maxX);
        }
        double minZ=Double.POSITIVE_INFINITY,maxZ=Double.NEGATIVE_INFINITY;
        for(var p:corners){minZ=Math.min(minZ,p.z);maxZ=Math.max(maxZ,p.z);}
        if(maxZ<area.minZ-1e-7 || minZ>area.maxZ+1e-7)return;
        double step=Math.min(SLICE,Math.min(local.getXsize(),local.getZsize())/6);
        int first=(int)Math.floor(Math.max(minZ,area.minZ-1e-7)/step);
        int last=(int)Math.floor(Math.min(maxZ,area.maxZ+1e-7)/step);
        for(int i=first;i<=last;i++){
            double z0=Math.max(minZ,i*step),z1=Math.min(maxZ,(i+1)*step);
            if(z1-z0<1e-7)continue;
            var start=span(corners,z0);
            var end=span(corners,z1);
            double x0=Math.max(start[0],end[0]),x1=Math.min(start[1],end[1]);
            if(x1-x0>1e-7 && x1>=area.minX-1e-7 && x0<=area.maxX+1e-7)
                out.add(swap?Shapes.box(z0,bottom,x0,z1,top,x1):Shapes.box(x0,bottom,z0,x1,top,z1));
        }
    }
    private static double[] span(Vec3[] corners,double z){
        double left=Double.POSITIVE_INFINITY,right=Double.NEGATIVE_INFINITY;
        for(int c=0;c<4;c++){
            var a=corners[c];
            var b=corners[(c+1)%4];
            if(Math.abs(a.z-z)<1e-8){left=Math.min(left,a.x);right=Math.max(right,a.x);}
            if(Math.abs(a.z-b.z)<1e-8)continue;
            double f=(z-a.z)/(b.z-a.z);
            if(f>=-1e-8&&f<=1+1e-8){
                double x=a.x+(b.x-a.x)*f;
                left=Math.min(left,x);right=Math.max(right,x);
            }
        }
        return new double[]{left,right};
    }

    static FishingShip supporting(Player player){
        if(!OceanMaterials.ocean(player.level()))return null;
        if(player.getVehicle() instanceof FishingShip ship)return ship;
        for(var ship:player.level().getEntitiesOfClass(FishingShip.class,search(player.getBoundingBox(),ShipDeck.DECK_SEARCH_HEIGHT),FishingShip::isAlive))
            if(ship.supports(player,ship.deckPose()))return ship;
        return null;
    }

    static AABB search(AABB bounds,double height){
        return bounds.inflate(ShipDeck.SEARCH_REACH,height,ShipDeck.SEARCH_REACH);
    }

    static boolean hullOccupied(FishingShip ship,AABB hull,FishingShip ignore){
        return hullOccupied(ship,ship.deckPose(),hull,ignore);
    }
    static boolean withinHull(FishingShip ship,AABB target){
        for(var section:ShipDeck.plan(ship.tier()).footprint())
            if(ship.deckPose().overlaps(section,target))return true;
        return false;
    }
    static boolean hullOccupied(FishingShip ship,ShipDeck.Pose pose,AABB hull,FishingShip ignore){
        return !ship.level().getEntitiesOfClass(FishingShip.class,search(hull,0),
            other->other!=ship && other!=ignore && other.isAlive() && other.getBoundingBox().intersects(hull)
                && hullsOverlap(ship,pose,other)).isEmpty();
    }
    private static boolean hullsOverlap(FishingShip ship,ShipDeck.Pose pose,FishingShip other){
        var otherPose=other.deckPose();
        for(var a:ShipDeck.plan(ship.tier()).footprint())
            for(var b:ShipDeck.plan(other.tier()).footprint())
                if(pose.overlaps(a,otherPose,b))return true;
        return false;
    }

    // The dedicated server's floating check normally sees only block states.
    public static boolean noSupport(boolean vanilla,Entity entity){
        return vanilla && (!(entity instanceof Player player) || supporting(player)==null);
    }
}

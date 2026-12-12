package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Full-sized standing player routed through the actual world-aligned physics shapes. */
public final class ShipRouteTest {
    private static final double WIDTH=.60,HEIGHT=1.80,STEP=.6,GRID=.16,EPS=1e-5;
    private static final int[][] NEIGHBORS={{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};

    private record Cell(int x,int z){}
    private record Node(Cell cell,double height){}

    private static final class Index {
        private final Map<Cell,List<AABB>> bins=new HashMap<>();
        Index(List<VoxelShape> shapes){
            for(var shape:shapes){
                var b=shape.bounds();
                for(int x=block(b.minX);x<=block(b.maxX);x++)for(int z=block(b.minZ);z<=block(b.maxZ);z++)
                    bins.computeIfAbsent(new Cell(x,z),ignored->new ArrayList<>()).add(b);
            }
        }
        private static int block(double value){return (int)Math.floor(value);}
        boolean hits(AABB body){
            for(int x=block(body.minX);x<=block(body.maxX);x++)for(int z=block(body.minZ);z<=block(body.maxZ);z++)
                for(var b:bins.getOrDefault(new Cell(x,z),List.of()))if(b.intersects(body))return true;
            return false;
        }
    }

    private final ShipDeck.Plan plan;
    private final ShipDeck.Pose pose;
    private final Index obstacles,decks;
    private final Map<Cell,List<Node>> grid=new HashMap<>();

    private ShipRouteTest(int tier,int yaw){
        plan=ShipDeck.plan(tier);
        pose=new ShipDeck.Pose(new Vec3(71.437,62.31,-20.273),yaw);
        var volume=new AABB(pose.origin(),pose.origin()).inflate(plan.halfLength()+3,13,plan.halfLength()+3);
        var walls=new ArrayList<VoxelShape>();
        var floors=new ArrayList<VoxelShape>();
        ShipCollision.collect(plan,pose,volume,tier>1,tier>1,walls,floors);
        obstacles=new Index(walls);
        decks=new Index(floors);
    }

    public static void main(String[] args){
        for(int tier=1;tier<=4;tier++)
            for(int yaw:new int[]{0,19,37,73,90,121,173,-137})new ShipRouteTest(tier,yaw).verify();
        System.out.println("Ship routes: all 4 tiers, 8 headings each; player 0.60 x 1.80; stations, cabin, hatch and stern stairs");
    }

    private void verify(){
        int tier=plan.tier();
        double deck=ShipDeck.floor(tier),length=plan.halfLength();
        var upper=walk(near(plan.boarding(1)));
        require(reaches(upper,plan.boarding(-1),.33),"connection between port and starboard boarding points");
        var lower=tier<3?Set.<Node>of():walk(near(new Vec3(0,ShipDeck.HOLD_FLOOR,ShipDeck.lowerLandingZ(tier))));
        for(var station:ShipDeck.Station.values()){
            if(!station.available(plan,tier) || station.boardingSide()!=0)continue;
            var zone=plan.stations().get(station.ordinal());
            boolean downstairs=tier>=3 && station!=ShipDeck.Station.HATCH
                && Math.abs(plan.furniture(station).minY-ShipDeck.HOLD_FLOOR)<EPS;
            require(canUse(downstairs?lower:upper,station,zone.getCenter()),"route or line of sight to "+station);
        }
        for(int side:new int[]{-1,1}){
            require(reaches(upper,new Vec3(side*.71,deck,plan.helm().z-.17),.31)
                || reaches(upper,new Vec3(side*.71,deck,plan.helm().z+.29),.31),"passage beside helm "+side);
            require(reaches(upper,new Vec3(side*.60,deck,length-(tier==1?1.05:.75)),.41),"bow walkway "+side);
        }
        if(tier<3)return;
        double door=-3.65+ShipDeck.cabinShift(tier);
        require(reaches(upper,new Vec3(0,deck,door-.69),.21)
            && reaches(upper,new Vec3(0,deck,door+.40),.21),"cabin doorway crossed in standing pose");
        require(reaches(upper,new Vec3(0,deck,ShipDeck.upperLandingZ(tier)),.21),"upper hatch landing");
        require(canUse(lower,ShipDeck.Station.HATCH,plan.stations().get(ShipDeck.Station.HATCH.ordinal()).getCenter()),"lower ladder");
        var nest=walk(near(new Vec3(0,ShipDeck.crowsNestTop(tier),plan.mastZ()-1.22)));
        require(reaches(nest,new Vec3(0,ShipDeck.crowsNestTop(tier),plan.mastZ()-1.22),.25),"crow's nest lookout standing area");
        require(reaches(nest,new Vec3(-.76,ShipDeck.crowsNestTop(tier),plan.mastZ()-.55),.30)
            && reaches(nest,new Vec3(.76,ShipDeck.crowsNestTop(tier),plan.mastZ()-.55),.30),"crow's nest side wings around hatch");
        require(canUse(nest,ShipDeck.Station.CROWS_NEST,new Vec3(0,ShipDeck.crowsNestTop(tier)+.80,plan.mastZ()-.24)),"crow's nest top ladder");
        require(reaches(lower,new Vec3(0,ShipDeck.HOLD_FLOOR,-length+.65),.29),"lower stern");
        require(reaches(lower,new Vec3(0,ShipDeck.HOLD_FLOOR,length-.65),.29),"lower bow");
        if(tier==4){
            var top=plan.sternStructure().get(0);
            require(reaches(upper,new Vec3(1,top.maxY,top.getCenter().z),.55),"stairs to quarterdeck");
        }
    }

    private Node near(Vec3 point){
        var cell=new Cell((int)Math.round(point.x/GRID),(int)Math.round(point.z/GRID));
        Node nearest=null;
        double distance=.55*.55;
        for(int x=cell.x-3;x<=cell.x+3;x++)for(int z=cell.z-3;z<=cell.z+3;z++)
            for(var node:nodes(new Cell(x,z))){
                var offset=loc(node).subtract(point);
                if(Math.abs(offset.y)>.1 || offset.lengthSqr()>=distance)continue;
                nearest=node;
                distance=offset.lengthSqr();
            }
        require(nearest!=null,"no standing space near "+point);
        return nearest;
    }

    private Set<Node> walk(Node start){
        var visited=new HashSet<Node>();
        var queue=new ArrayDeque<Node>();
        visited.add(start);
        queue.add(start);
        while(!queue.isEmpty()){
            var from=queue.remove();
            for(var step:NEIGHBORS){
                for(var next:nodes(new Cell(from.cell.x+step[0],from.cell.z+step[1]))){
                    if(visited.contains(next) || Math.abs(from.height-next.height)>STEP+EPS)continue;
                    if(connected(from,next)){visited.add(next);queue.add(next);}
                }
            }
        }
        return visited;
    }

    private List<Node> nodes(Cell cell){
        return grid.computeIfAbsent(cell,key->{
            var nodes=new ArrayList<Node>();
            double x=key.x*GRID,z=key.z*GRID;
            if(Math.abs(x)>plan.halfWidth() || Math.abs(z)>plan.halfLength())return nodes;
            var levels=new HashSet<Double>();
            for(var floor:plan.surfaces()){
                if(!plan.walkway(floor) || x<floor.minX-.32 || x>floor.maxX+.32
                    || z<floor.minZ-.32 || z>floor.maxZ+.32 || !levels.add(floor.maxY))continue;
                var foot=pose.world(new Vec3(x,floor.maxY,z));
                var body=body(foot);
                var sole=new AABB(body.minX,foot.y-.016,body.minZ,body.maxX,foot.y+EPS,body.maxZ);
                if(decks.hits(sole) && !blocked(body))nodes.add(new Node(key,floor.maxY));
            }
            return nodes;
        });
    }

    private boolean connected(Node from,Node to){
        var a=pose.world(loc(from));
        var b=pose.world(loc(to));
        double height=Math.max(a.y,b.y);
        var raisedA=new Vec3(a.x,height,a.z);
        var raisedB=new Vec3(b.x,height,b.z);
        // Vertical step and both axes in vanilla order, including the space swept by a running player's body.
        if(blocked(body(a).expandTowards(0,height-a.y,0)) || blocked(body(b).expandTowards(0,height-b.y,0)))return false;
        double x=b.x-a.x,z=b.z-a.z;
        var middle=Math.abs(x)<Math.abs(z)?new Vec3(a.x,height,b.z):new Vec3(b.x,height,a.z);
        return !blocked(body(raisedA).minmax(body(middle))) && !blocked(body(middle).minmax(body(raisedB)));
    }

    private boolean blocked(AABB b){return obstacles.hits(b)||decks.hits(b);}

    private static boolean reaches(Set<Node> nodes,Vec3 point,double radius){
        return nodes.stream().map(ShipRouteTest::loc)
            .anyMatch(other->Math.abs(other.y-point.y)<.12 && other.distanceToSqr(point)<=radius*radius);
    }

    private boolean canUse(Set<Node> nodes,ShipDeck.Station station,Vec3 target){
        for(var node:nodes){
            var eye=loc(node).add(0,1.62,0);
            if(eye.distanceToSqr(target)>9)continue;
            var hit=ShipStations.pick(plan,plan.tier(),eye,target);
            if(hit!=null && hit.station()==station && ShipStations.validate(plan,plan.tier(),station,eye,hit.point(),3.0)==null)
                return true;
        }
        return false;
    }

    private static Vec3 loc(Node node){return new Vec3(node.cell.x*GRID,node.height,node.cell.z*GRID);}
    private static AABB body(Vec3 p){
        double half=WIDTH*.5;
        return new AABB(p.x-half,p.y+EPS,p.z-half,p.x+half,p.y+HEIGHT-EPS,p.z+half);
    }
    private void require(boolean good,String message){
        if(!good)throw new AssertionError("Tier "+plan.tier()+" at "+pose.yaw()+" degrees: "+message);
    }
}

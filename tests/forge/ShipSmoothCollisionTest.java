package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class ShipSmoothCollisionTest {
    private static final int TICKS=240;
    private static final double HALF=.30;
    private static final float[] ANGLES={19f,37f,127f,213f,311f};

    public static void main(String[] args){
        reproducesOldStaircase();
        verifiesCornersAndVerticalMotion();
        verifiesRotatedCornersAndVelocity();
        verifiesFloorRecoveryAndMetadata();
        for(int tier=1;tier<=4;tier++){
            for(double floor:tier<3?new double[]{ShipDeck.floor(tier)}:new double[]{ShipDeck.floor(tier),ShipDeck.HOLD_FLOOR})
                for(int state=0;state<3;state++)run(tier,floor,state);
            verifiesBulwarkAndJump(tier);
            if(tier>=3)verifiesLowerDeckCorners(tier);
        }
        System.out.println("Smooth collisions: 4 ships x 5 intermediate angles x 240 ticks (bulwarks, gunports, seams, rotated corners, lower-deck corners, floor recovery, jump clearance)");
    }

    private static void run(int tier,double floor,int state){
        var plan=ShipDeck.plan(tier);
        double side=tier==2?1:-1;
        double width=plan.halfWidth();
        Vec3 local=new Vec3(side*(width-.70),floor,tier==1?.79:1.01);
        for(int tick=0;tick<TICKS;tick++){
            var pose=new ShipDeck.Pose(new Vec3(73.4+(state==0?0:tick*.028),64.2,-91.3+(state==0?0:tick*.016)),
                state==2?(float)(37+1.75*Math.sin(tick*.045)):37);
            boolean slide=tick>=60;
            double pace=tier==1?.001:.003;
            double along=slide?(tick/20%2==0?pace:-pace):0;
            var ask=pose.world(new Vec3(side*.058,0,along)).subtract(pose.origin());
            var feet=pose.world(local);
            var box=body(feet);
            var result=ShipSweep.horizontal(parts(plan,pose,box.inflate(.20)),box,ask);
            var moved=pose.local(feet.add(result.motion()));
            check(side*(moved.x-local.x)>=-2e-7,"outward kick at tier "+tier+" tick "+tick);
            check(side*moved.x<width-.44,"passed through wall at tier "+tier+" tick "+tick);
            if(tick>=12){
                check(result.contact()!=null,"wall pressure left the contact at tier "+tier+" tick "+tick);
                check(Math.abs(moved.z-local.z-along)<2e-6,"stick-slip along wall at tier "+tier+" state "+state+" tick "+tick
                    +" from "+local+" to "+moved+" instead of "+along+" hit "+result.contact());
                if(state!=2)check(Math.abs(moved.x-local.x)<2e-6,"contact drift at tier "+tier+" tick "+tick);
            }
            local=moved;
        }
    }

    private static void verifiesBulwarkAndJump(int tier){
        var plan=ShipDeck.plan(tier);
        double deck=ShipDeck.floor(tier);
        double width=plan.halfWidth();
        for(float yaw:ANGLES){
            var pose=new ShipDeck.Pose(new Vec3(41.23,64.17,-18.89),yaw);
            if(tier==1){
                // Skiff stern bulwark (2.01 blocks wide); verify 240-tick sustained pressure with zero penetration,
                // zero bulwark climb, stable floor support, and clean jump clearance over the 0.89-block rail.
                Vec3 local=new Vec3(0,deck,-plan.halfLength()+.70);
                double dir=1;
                for(int tick=0;tick<TICKS;tick++){
                    if(local.x>=0.18)dir=-1;
                    if(local.x<=-0.18)dir=1;
                    var feet=pose.world(local);
                    var box=body(feet);
                    var nearby=parts(plan,pose,box.inflate(.45));
                    var vert=ShipSweep.vertical(nearby,box,-0.0784);
                    check(Math.abs(vert.motion().y)<1e-6 && vert.contact()!=null,"lost floor support on skiff yaw="+yaw+" tick="+tick);
                    var ask=pose.world(new Vec3(dir*.015,0,-.065)).subtract(pose.origin());
                    var horiz=ShipSweep.horizontal(nearby,box.move(vert.motion()),ask);
                    var moved=pose.local(feet.add(vert.motion()).add(horiz.motion()));
                    check(Math.abs(moved.y-deck)<1e-6,"vertical hop on skiff stern yaw="+yaw+" tick="+tick);
                    check(moved.z>-plan.halfLength()+.40,"penetrated skiff stern bulwark yaw="+yaw+" tick="+tick+" z="+moved.z);
                    local=moved;
                }
                var jumpStart=pose.world(new Vec3(0,deck+1.05,-plan.halfLength()+.65));
                var jumpBox=body(jumpStart);
                var jumpAsk=pose.world(new Vec3(0,0,-.45)).subtract(pose.origin());
                var jumpRes=ShipSweep.horizontal(parts(plan,pose,jumpBox.inflate(.8)),jumpBox,jumpAsk);
                check(jumpRes.motion().distanceToSqr(jumpAsk)<1e-6,"normal jump over skiff stern bulwark blocked yaw="+yaw);
                continue;
            }
            // Sustained diagonal walk along side bulwark (including gunport zones on Tiers 3-4) for 240 ticks.
            int side=tier==2?1:-1;
            double zStart=tier>=3?4.8:1.2;
            double zMax=tier==4?8.5:(tier==3?6.5:1.65);
            double zMin=tier>=3?4.6:1.10;
            Vec3 local=new Vec3(side*(width-.72),deck,zStart);
            double dir=1;
            for(int tick=0;tick<TICKS;tick++){
                if(local.z>=zMax)dir=-1;
                if(local.z<=zMin)dir=1;
                double along=dir*.04;
                var feet=pose.world(local);
                var box=body(feet);
                var nearby=parts(plan,pose,box.inflate(.45));
                var vert=ShipSweep.vertical(nearby,box,-0.0784);
                check(Math.abs(vert.motion().y)<1e-6 && vert.contact()!=null,"lost floor support along bulwark T"+tier+" yaw="+yaw+" tick="+tick);
                var ask=pose.world(new Vec3(side*.07,0,along)).subtract(pose.origin());
                var horiz=ShipSweep.horizontal(nearby,box.move(vert.motion()),ask);
                var moved=pose.local(feet.add(vert.motion()).add(horiz.motion()));
                check(Math.abs(moved.y-deck)<1e-6,"unexpected vertical hop on bulwark T"+tier+" yaw="+yaw+" tick="+tick+" y="+moved.y);
                check(side*(moved.x-local.x)>=-1e-6,"outward kick on bulwark T"+tier+" yaw="+yaw+" tick="+tick+" local="+local+" moved="+moved+" hit="+horiz.contact());
                check(side*moved.x<width-.44,"penetrated bulwark T"+tier+" yaw="+yaw+" tick="+tick);
                var raised=box.move(0,0.60,0);
                var across=ShipSweep.horizontal(nearby,raised,ask);
                check(across.motion().horizontalDistanceSqr()<=horiz.motion().horizontalDistanceSqr()+1e-4,
                    "bulwark allowed false 0.6 step-up at T"+tier+" yaw="+yaw+" z="+local.z);
                local=moved;
            }
            var jumpStart=pose.world(new Vec3(side*(width-.65),deck+1.05,zStart));
            var jumpBox=body(jumpStart);
            var jumpAsk=pose.world(new Vec3(side*.45,0,0)).subtract(pose.origin());
            var jumpRes=ShipSweep.horizontal(parts(plan,pose,jumpBox.inflate(.8)),jumpBox,jumpAsk);
            check(jumpRes.motion().distanceToSqr(jumpAsk)<1e-6,"normal jump over bulwark was blocked at T"+tier+" yaw="+yaw);
        }
    }

    private static void verifiesLowerDeckCorners(int tier){
        var plan=ShipDeck.plan(tier);
        double floor=ShipDeck.HOLD_FLOOR;
        // Test pressing diagonally into crew corner (aft-starboard near beds/wall), arch corner, and cargo chest corner.
        double[] cornerStarts={
            tier==4?-13.8:-10.4,  // crew quarters near beds & hull wall
            tier==4?-6.6:-6.8,    // near arch / galley wall
            tier==4?3.2:2.8       // cargo near chests & hull wall
        };
        for(float yaw:ANGLES){
            var pose=new ShipDeck.Pose(new Vec3(-27.61,64.09,52.44),yaw);
            for(double z0:cornerStarts){
                Vec3 local=new Vec3(0.45,floor,z0);
                for(int tick=0;tick<TICKS;tick++){
                    var feet=pose.world(local);
                    var box=body(feet);
                    var nearby=parts(plan,pose,box.inflate(.45));
                    var vert=ShipSweep.vertical(nearby,box,-0.0784);
                    check(Math.abs(vert.motion().y)<1e-6 && vert.contact()!=null,
                        "lost lower-deck floor support T"+tier+" yaw="+yaw+" z="+z0+" tick="+tick);
                    var ask=pose.world(new Vec3(.08,0,-.06)).subtract(pose.origin());
                    var res=ShipSweep.horizontal(nearby,box.move(vert.motion()),ask);
                    var moved=pose.local(feet.add(vert.motion()).add(res.motion()));
                    check(Math.abs(moved.y-floor)<1e-6,"vertical jump in lower corner T"+tier+" yaw="+yaw+" tick="+tick);
                    // Once settled in corner, verify zero backward kick opposite to requested direction
                    if(tick>40){
                        var delta=moved.subtract(local);
                        var localAsk=new Vec3(.08,0,-.06);
                        check(localAsk.dot(delta)>=-1e-6,"corner kickback T"+tier+" yaw="+yaw+" z0="+z0+" tick="+tick+" delta="+delta);
                    }
                    local=moved;
                }
            }
        }
    }

    private static void verifiesRotatedCornersAndVelocity(){
        for(float yaw:ANGLES){
            var pose=new ShipDeck.Pose(new Vec3(10.5,64,-8.25),yaw);
            var corner=List.of(
                new ShipSweep.Part(pose,new AABB(1,0,-3,1.20,3,3),"wall_a",ShipDeck.SurfaceType.WALL),
                new ShipSweep.Part(pose,new AABB(-3,0,1,3,3,1.20),"wall_b",ShipDeck.SurfaceType.WALL),
                new ShipSweep.Part(pose,new AABB(-3,-.20,-3,3,0,3),"floor",ShipDeck.SurfaceType.FLOOR));
            Vec3 local=new Vec3(.55,0,.55);
            for(int tick=0;tick<TICKS;tick++){
                var feet=pose.world(local);
                var box=body(feet);
                var ask=pose.world(new Vec3(.12,0,.10)).subtract(pose.origin());
                var res=ShipSweep.horizontal(corner,box,ask);
                var moved=pose.local(feet.add(res.motion()));
                if(tick>=4){
                    check(res.motion().lengthSqr()<1e-10,"rotated corner oscillation at yaw="+yaw+" tick="+tick+" moved="+res.motion());
                    var normals=new ArrayList<Vec3>();
                    for(var hit:res.contacts())if(Math.abs(hit.normal().y)<1e-6)normals.add(hit.normal());
                    if(normals.size()>=2){
                        var vel=ShipSweep.constrainVelocity(ask,normals);
                        check(vel.horizontalDistanceSqr()<1e-10,"residual velocity into rotated corner at yaw="+yaw+" vel="+vel);
                    }
                }
                local=moved;
            }
        }
    }

    private static void verifiesFloorRecoveryAndMetadata(){
        var pose=new ShipDeck.Pose(new Vec3(0,64,0),37);
        var floorPart=new ShipSweep.Part(pose,new AABB(-4,3.20,-8,4,3.36,8),"upper_deck",ShipDeck.SurfaceType.FLOOR);
        // Simulate 0.002 and 0.025 sub-floor embedding from water-level / packet quantization.
        for(double dip:new double[]{0.0005,0.002,0.025}){
            var box=body(new Vec3(0,64+3.36-dip,0));
            var vert=ShipSweep.vertical(List.of(floorPart),box,-0.0784);
            check(vert.contact()!=null && Math.abs(vert.motion().y-dip)<1e-9,
                "floor recovery failed for dip="+dip+" got dy="+vert.motion().y);
            // Floor slab barely above feet must not act as horizontal wall.
            var horiz=ShipSweep.horizontal(List.of(floorPart),body(new Vec3(0,64+3.36-0.005,0)),new Vec3(.1,0,.1));
            check(horiz.contact()==null && horiz.motion().distanceToSqr(new Vec3(.1,0,.1))<1e-12,
                "floor slab blocked horizontal slide");
        }
        // Check metadata cleanliness and bounded collision count across all 4 tiers.
        for(int tier=1;tier<=4;tier++){
            var plan=ShipDeck.plan(tier);
            check(!plan.collisionParts().isEmpty(),"empty collisionParts tier "+tier);
            check(plan.collisionParts().size()<180,"too many micro-cuboids tier "+tier+": "+plan.collisionParts().size());
            for(var part:plan.collisionParts()){
                check(part.name()!=null && !part.name().isBlank(),"missing part name tier "+tier);
                check(part.type()!=null,"missing surface type tier "+tier);
            }
        }
    }

    private static List<ShipSweep.Part> parts(ShipDeck.Plan plan,ShipDeck.Pose pose,AABB area){
        var parts=new ArrayList<ShipSweep.Part>();
        for(var cp:plan.collisionParts()){
            var part=new ShipSweep.Part(pose,cp.bounds(),cp.name(),cp.type());
            if(part.bottom()<area.maxY && part.top()>area.minY && part.overlaps(area))parts.add(part);
        }
        return parts;
    }

    private static void reproducesOldStaircase(){
        var pose=new ShipDeck.Pose(new Vec3(12.13,64,20.37),37);
        var localWall=new AABB(-.12,0,-8,.12,3,8);
        var part=new ShipSweep.Part(pose,localWall);
        var local=new Vec3(part.radius(body(Vec3.ZERO),part.right())+.004,0,0);
        var feet=pose.world(local);
        var requested=pose.world(new Vec3(-.075,0,.017)).subtract(pose.origin());
        var mask=new ArrayList<VoxelShape>();
        ShipCollision.appendSlices(mask,localWall,pose,body(feet).inflate(.65));
        var x=Shapes.collide(Direction.Axis.X,body(feet),mask,requested.x);
        var z=Shapes.collide(Direction.Axis.Z,body(feet).move(x,0,0),mask,requested.z);
        var stair=pose.local(feet.add(x,0,z)).subtract(local);
        var smooth=pose.local(feet.add(ShipSweep.horizontal(List.of(part),body(feet),requested).motion())).subtract(local);
        check(Math.abs(stair.z-.017)>.003 || Math.abs(stair.x)>.0005,"staircase did not reproduce the discontinuity");
        check(Math.abs(smooth.z-.017)<1e-8 && Math.abs(smooth.x+.004)<1e-8,"exact tangent not preserved");
        System.out.printf(java.util.Locale.ROOT,"37° wall, requested tangent %.3f, legacy %.6f, exact %.6f%n",.017,stair.z,smooth.z);
    }

    private static void verifiesCornersAndVerticalMotion(){
        var pose=new ShipDeck.Pose(Vec3.ZERO,0);
        var corner=List.of(new ShipSweep.Part(pose,new AABB(1,0,-3,1.20,3,3)),
            new ShipSweep.Part(pose,new AABB(-3,0,1,3,3,1.20)),
            new ShipSweep.Part(pose,new AABB(-3,-.20,-3,3,0,3),"floor",ShipDeck.SurfaceType.FLOOR));
        var box=body(new Vec3(.60,0,.60));
        var first=ShipSweep.horizontal(corner,box,new Vec3(.30,0,.26)).motion();
        check(first.distanceToSqr(new Vec3(.10,0,.10))<1e-12,"corner overshoot");
        var atCorner=box.move(first);
        for(int i=0;i<TICKS;i++)
            check(ShipSweep.horizontal(corner,atCorner,new Vec3(.30,0,.26)).motion().lengthSqr()<1e-12,"corner oscillation");
        check(ShipSweep.vertical(corner,box,-.42).motion().y==0,"floor landing");
        check(ShipSweep.vertical(corner,box,.42).motion().y==.42,"jump blocked in the open");
    }

    private static AABB body(Vec3 feet){
        return new AABB(feet.x-HALF,feet.y,feet.z-HALF,feet.x+HALF,feet.y+1.80,feet.z+HALF);
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}

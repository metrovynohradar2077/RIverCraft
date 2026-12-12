package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class ShipHotfixTest {
    public static void main(String[] args) throws Exception{
        seats();
        clickedTargets();
        for(int tier=1;tier<=4;tier++)geometry(tier);
        bytecode();
        if(args.length==1)release(java.nio.file.Path.of(args[0]));
        System.out.println("2/4/6 stable seats; four-berth lower holds; mouse rotation and no vanilla push; ladders and hull approach at 121 headings OK");
    }

    private static void release(java.nio.file.Path jarPath)throws Exception{
        check(java.nio.file.Files.size(jarPath)>0,"empty release jar");
        int classes=0;
        try(var jar=new java.util.zip.ZipFile(jarPath.toFile())){
            var entries=jar.entries();
            while(entries.hasMoreElements()){
                var entry=entries.nextElement();
                if(!entry.getName().endsWith(".class"))continue;
                try(var stream=jar.getInputStream(entry)){new ClassReader(stream).accept(new ClassNode(),0);}
                classes++;
            }
            check(classes>0,"release has no classes");
            check(jar.getEntry("com/rivercraft/fishing/FishingShip.class")!=null,"ship class missing");
            check(new String(jar.getInputStream(jar.getEntry("com/rivercraft/fishing/FishingNetwork.class")).readAllBytes(),
                java.nio.charset.StandardCharsets.ISO_8859_1).contains("7.4.13"),"network version");
            check(new String(jar.getInputStream(jar.getEntry("META-INF/mods.toml")).readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8).contains("version=\"7.4.13\""),"mod version");
        }
        System.out.println("Release JAR: "+classes+" class files parsed with ASM; version 7.4.13 OK");
    }

    private static void clickedTargets(){
        for(int tier=1;tier<=4;tier++){
            var plan=ShipDeck.plan(tier);
            for(var station:ShipDeck.Station.values()){
                if(!station.available(plan,tier))continue;
                var point=plan.stations().get(station.ordinal()).getCenter();
                var eye=tier>=3 && Math.abs(plan.furniture(station).minY-ShipDeck.HOLD_FLOOR)<1e-6
                    ?new Vec3(Math.copySign(.65,point.x),ShipDeck.HOLD_FLOOR+1.645,point.z)
                    :station.boardingSide()!=0?point.add(station.boardingSide()*.8,.19,0)
                    :station==ShipDeck.Station.HATCH?new Vec3(0,ShipDeck.floor(tier)+1.62,ShipDeck.upperLandingZ(tier))
                    :point.add(0,.98,.12);
                var click=ShipStations.pick(plan,tier,eye,point);
                check(click!=null && click.station()==station,"click chooses own zone: "+tier+" "+station+" -> "+click);
                String failure=ShipStations.validate(plan,tier,station,eye.add(.015,0,0),click.point(),3.25);
                check(failure==null,"server accepts sampled zone "+tier+" "+station+": "+failure);
                check("station_reach".equals(ShipStations.validate(plan,tier,station,eye.add(0,7,0),click.point(),3.25)),"explicit range error");
                check("station_missed".equals(ShipStations.validate(plan,tier,station,eye,point.add(9,0,0),3.25)),"reject stale or forged point");
            }
        }
        var plan=ShipDeck.plan(3);
        var chest=plan.stations().get(ShipDeck.Station.CABIN_CHEST.ordinal()).getCenter();
        var outside=new Vec3(-plan.halfWidth()-.3,chest.y,chest.z);
        check("station_blocked".equals(ShipStations.validate(plan,3,ShipDeck.Station.CABIN_CHEST,outside,chest,4)),
            "must not open a chest through the cabin wall");
    }

    private static void seats(){
        for(int tier=1;tier<=4;tier++){
            var plan=ShipDeck.plan(tier);
            int capacity=tier==4?6:2*tier;
            check(plan.seats().size()==capacity,"capacity");
            var saved=new UUID[capacity];
            var occupied=new boolean[capacity];
            var passenger=UUID.randomUUID();
            int chosen=ShipSeatAssignments.choose(1,true,saved,passenger,capacity,i->!occupied[i]);
            check(chosen==1 && !occupied[0],"bench before captain");
            occupied[chosen]=true;
            check(ShipSeatAssignments.choose(1,true,saved,UUID.randomUUID(),capacity,i->!occupied[i])==-1,"occupied seat");
            check(ShipSeatAssignments.choose(capacity,true,saved,UUID.randomUUID(),capacity,i->!occupied[i])==-1,"inactive seat");
            saved[1]=passenger;occupied[1]=false;
            check(ShipSeatAssignments.choose(-1,true,saved,passenger,capacity,i->!occupied[i])==1,"saved passenger must not become captain");
            check(ShipSeatAssignments.choose(-1,true,saved,UUID.randomUUID(),capacity,i->!occupied[i])!=0,"captain leaves");
            for(var station:ShipDeck.Station.values()){
                if(station.seat()<0 || !station.available(plan,tier))continue;
                var point=plan.stations().get(station.ordinal()).getCenter();
                var pick=ShipStations.pick(plan,tier,point.add(0,1,.07),point);
                check(pick!=null && pick.station()==station,"distinct seat target "+tier+" "+station);
            }
            for(var a:plan.seats())for(var b:plan.seats())
                if(a!=b)check(a.distanceToSqr(b)>.85,"seats intersect");
        }
    }

    private static void geometry(int tier){
        var plan=ShipDeck.plan(tier);
        double deck=ShipDeck.floor(tier);
        if(tier>=3){
            checkGrandDeck(plan);
            check(plan.halfLength()*2==(tier==3?30:40),"wrong ship length");
            check(plan.bottom()>=ShipDeck.WATERLINE,"hull extends below the waterline");
            check(ShipDeck.cannonZ(tier).size()==(tier==3?2:4),"wrong cannon count per side");
            var roof=plan.solid().stream().filter(p->p.bounds().minY==ShipDeck.CABIN_WALL_TOP && p.bounds().maxY==ShipDeck.ROOF).findFirst().orElseThrow().bounds();
            check(plan.solid().stream().filter(p->p.bounds().minY==deck && p.bounds().maxY==ShipDeck.CABIN_WALL_TOP)
                .noneMatch(p->p.bounds().intersects(roof)),"cabin walls overlap the roof");
            if(tier==4)check(plan.surfaces().stream().anyMatch(s->s.minY>ShipDeck.ROOF && s.maxZ<=-16.52),"quarterdeck intersects the cabin");
            check(plan.furniture(ShipDeck.Station.HOLD).minY==ShipDeck.HOLD_FLOOR
                && plan.furniture(ShipDeck.Station.CABIN_CHEST).minY==ShipDeck.HOLD_FLOOR,"chests are not on the second deck");
            check(Double.isNaN(plan.support(0,deck+.025,(ShipDeck.HATCH_AFT+ShipDeck.HATCH_FORE)*.5)),"central hatch is not open");
            check(!Double.isNaN(plan.support(0,deck+.025,ShipDeck.upperLandingZ(tier))),"upper ladder landing has no support");
            check(!Double.isNaN(plan.support(0,ShipDeck.HOLD_FLOOR+.025,ShipDeck.lowerLandingZ(tier))),"lower ladder landing has no support");
            for(int bed=0;bed<4;bed++){
                var berth=plan.berth(bed);
                check(berth.minY==ShipDeck.HOLD_FLOOR,"berth is not on the second deck");
                double aisle=berth.getCenter().x<0?-.52:.52;
                check(!Double.isNaN(plan.support(aisle,ShipDeck.HOLD_FLOOR+.025,berth.getCenter().z)),"berth aisle has no support");
            }
            var lowerBody=bodyAt(new ShipDeck.Pose(new Vec3(32.5,62.37,-31.5),0)
                .world(new Vec3(0,ShipDeck.HOLD_FLOOR+.025,ShipDeck.lowerLandingZ(tier))),.28,1.8);
            check(ShipCollision.deckShapes(plan,new ShipDeck.Pose(new Vec3(32.5,62.37,-31.5),0),lowerBody)
                .stream().noneMatch(s->s.bounds().intersects(lowerBody)),"lower hold landing obstructed");
        }
        for(int yaw=-180;yaw<=180;yaw+=3){
            // Moving and stationary poses have the same hull contacts. No anchor predicate
            // participates in deckShapes, so these checks cover either anchor position.
            for(var origin:new Vec3[]{new Vec3(32.5,62.37,-31.5),new Vec3(32.83,62.39,-31.18)}){
                var pose=new ShipDeck.Pose(origin,yaw);
                if(tier>=3){
                    var landing=bodyAt(pose.world(new Vec3(0,ShipDeck.HOLD_FLOOR+.025,ShipDeck.lowerLandingZ(tier))),.28,1.8);
                    check(ShipCollision.deckShapes(plan,pose,landing).stream().noneMatch(s->s.bounds().intersects(landing)),
                        "lower hold landing obstructed at heading "+yaw);
                    for(int bed=0;bed<4;bed++){
                        var berth=plan.berth(bed);
                        double aisle=berth.getCenter().x<0?-.52:.52;
                        var exit=bodyAt(pose.world(new Vec3(aisle,ShipDeck.HOLD_FLOOR+.025,berth.getCenter().z)),.28,1.8);
                        check(ShipCollision.deckShapes(plan,pose,exit).stream().noneMatch(s->s.bounds().intersects(exit)),
                            "berth exit obstructed at heading "+yaw+" bed "+bed);
                    }
                }
                for(int side:new int[]{-1,1}){
                    var ladder=side<0?ShipDeck.Station.BOARD_PORT:ShipDeck.Station.BOARD_STARBOARD;
                    var aim=plan.stations().get(ladder.ordinal()).getCenter();
                    var eye=new Vec3(side*(plan.halfWidth()+1.4),.51,0);
                    var from=pose.local(pose.world(eye));
                    var pick=ShipStations.pick(plan,tier,from,aim);
                    check(pick!=null && pick.station()==ladder,"boarding ray");
                    var spot=plan.boarding(side);
                    check(!Double.isNaN(plan.support(spot.x,spot.y,spot.z)),"boarding support");
                    var body=bodyAt(pose.world(spot),.28,1.8);
                    check(ShipCollision.deckShapes(plan,pose,body).stream().noneMatch(s->s.bounds().intersects(body)),"landing obstructed");
                    double hullY=tier>=3?ShipDeck.HULL_MID:.40;
                    check(!touch(plan,pose,new Vec3(side*(plan.halfWidth()+.17),hullY,0)),"side phantom collision");
                    check(touch(plan,pose,new Vec3(side*(plan.halfWidth()-.23),hullY,0)),"side solid hull");
                    check(!touch(plan,pose,new Vec3(0,hullY,side*(plan.halfLength()+.16))),"bow or stern phantom collision");
                    check(touch(plan,pose,new Vec3(0,hullY,side*(plan.halfLength()-.21))),"bow or stern solid hull");
                    if(tier>=2){
                        var passage=bodyAt(pose.world(new Vec3(side*.80,deck+.025,plan.mastZ())),.28,1.8);
                        check(ShipCollision.deckShapes(plan,pose,passage).stream().noneMatch(s->s.bounds().intersects(passage)),"mast walkway");
                    }
                }
            }
        }
    }

    private static void checkGrandDeck(ShipDeck.Plan plan){
        int tier=plan.tier();
        double deck=ShipDeck.floor(tier),length=plan.halfLength();
        var structure=new java.util.ArrayList<>(plan.cabinShell());
        structure.addAll(plan.sternStructure());
        for(int i=0;i<structure.size();i++)for(int j=i+1;j<structure.size();j++){
            var a=structure.get(i);
            var b=structure.get(j);
            double x=Math.min(a.maxX,b.maxX)-Math.max(a.minX,b.minX);
            double y=Math.min(a.maxY,b.maxY)-Math.max(a.minY,b.minY);
            double z=Math.min(a.maxZ,b.maxZ)-Math.max(a.minZ,b.minZ);
            check(x<=1e-6 || y<=1e-6 || z<=1e-6,"overlapping cabin, roof or stern volumes on tier "+tier+": "+a+" / "+b);
        }
        check(ShipDeck.HOLD_CEILING-ShipDeck.HOLD_FLOOR>=2.08,"low lower-deck ceiling");
        var interior=plan.interior();
        check(interior.rooms().size()==5 && interior.berths().size()==4 && interior.chests().size()==2,"missing room or fixture");
        var galley=interior.rooms().stream().filter(area->area.room()==ShipHold.Room.GALLEY).findFirst().orElseThrow();
        var mess=interior.rooms().stream().filter(area->area.room()==ShipHold.Room.MESS).findFirst().orElseThrow();
        check(tier==4?galley.bow()<=mess.aft():galley.side()==1 && mess.side()==-1,"identical mess and galley layouts");
        for(var station:new ShipDeck.Station[]{ShipDeck.Station.GALLEY,ShipDeck.Station.WORKBENCH,ShipDeck.Station.HOLD,
                ShipDeck.Station.CABIN_CHEST,ShipDeck.Station.BED,ShipDeck.Station.BED_2,ShipDeck.Station.BED_3,ShipDeck.Station.BED_4}){
            var fitting=plan.furniture(station);
            check(Math.abs(fitting.minY-ShipDeck.HOLD_FLOOR)<1e-6,"fixture off the lower deck "+station);
            check(interior.solid().stream().noneMatch(piece->piece.bounds().intersects(fitting)),
                "decoration intersects interactive furniture "+station+" tier "+tier);
        }
        var shaft=new AABB(-.39,ShipDeck.HOLD_FLOOR+.03,ShipDeck.HATCH_AFT+.24,
            .39,deck+.11,ShipDeck.HATCH_FORE-.05);
        check(plan.solid().stream().noneMatch(p->p.bounds().intersects(shaft)),"center hatch blocked by deck section");
        for(int degrees:new int[]{0,37,81,123,179}){
            var pose=new ShipDeck.Pose(new Vec3(71,62,-19),degrees);
            for(double z=-length+.65;z<length-.65;z+=.20){
                var local=new Vec3(0,ShipDeck.HOLD_FLOOR+.025,z);
                var point=pose.world(local);
                var body=bodyAt(point,.299,1.8);
                var dropped=bodyAt(point,.125,.25);
                check(!Double.isNaN(plan.support(local.x,local.y,local.z)) &&
                    ShipCollision.deckShapes(plan,pose,body).stream().noneMatch(s->s.bounds().intersects(body)),
                    "lower walkway at "+z+" heading "+degrees+" tier "+tier);
                check(ShipCollision.deckShapes(plan,pose,dropped.move(0,-.08,0)).stream()
                    .anyMatch(s->s.bounds().intersects(dropped.move(0,-.08,0))),"missing dropped-item support");
            }
        }
        for(double z:new double[]{-length+.35,-length*.7,-length*.3,2, length*.64,length-.35}){
            double railAt=plan.solid().stream().map(ShipDeck.Piece::bounds)
                .filter(part->part.minY==deck+.82 && z>part.minZ && z<part.maxZ)
                .mapToDouble(part->part.maxX).max().orElse(0);
            check(railAt>0,"missing handrail at "+z+" tier "+tier);
        }
    }

    private static boolean touch(ShipDeck.Plan plan,ShipDeck.Pose pose,Vec3 local){
        var point=pose.world(local);
        var probe=new AABB(point,point).inflate(.04);
        return ShipCollision.deckShapes(plan,pose,probe).stream().anyMatch(s->s.bounds().contains(point));
    }
    private static AABB bodyAt(Vec3 point,double half,double height){
        return new AABB(point.x-half,point.y,point.z-half,point.x+half,point.y+height,point.z+half);
    }

    private static void bytecode() throws Exception{
        var ship=new ClassNode();
        try(var stream=ShipHotfixTest.class.getResourceAsStream("FishingShip.class")){
            new ClassReader(stream).accept(ship,0);
        }
        for(var method:ship.methods){
            if(method.name.equals("positionRider")){
                for(var op:method.instructions)if(op instanceof MethodInsnNode call){
                    check(!call.owner.equals("net/minecraft/world/entity/vehicle/Boat"),"vanilla rider yaw");
                    check(!call.name.contains("Rot") && !call.name.equals("turn"),"forced rider angle");
                }
            }
            if(method.name.equals("addPassenger"))
                for(var op:method.instructions)if(op instanceof MethodInsnNode call)
                    check(!call.name.equals("getMaxPassengers"),"berths must not be included in seating capacity");
            if(method.name.equals("onPassengerTurned") || method.name.equals("push") && method.desc.equals("(Lnet/minecraft/world/entity/Entity;)V"))
                for(var op:method.instructions)check(!(op instanceof MethodInsnNode),"yard yaw or push reapplied");
        }
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
}

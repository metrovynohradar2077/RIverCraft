package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Movement hook shared by LocalPlayer prediction and ServerPlayer validation. */
public final class ShipMotion {
    private static final double STEP_MIN_GAIN=1e-4;
    private static final ThreadLocal<Entity> VANILLA_QUERY=new ThreadLocal<>();
    private static final ThreadLocal<Trace> LAST_SWEEP=new ThreadLocal<>();

    enum Source { NONE, SWEEP, STEP, CARRY, SERVER_CORR, VANILLA }

    private record Result(Vec3 motion,ShipSweep.Hit contact,List<ShipSweep.Hit> contacts,
                          List<Vec3> wallNormals,boolean blockContact,int passes){}

    record Trace(Player player,Vec3 origin,Vec3 wanted,Vec3 moved,ShipSweep.Hit contact,
                 List<ShipSweep.Hit> contacts,List<Vec3> wallNormals,boolean blockContact,
                 Source source,int passes){
        boolean hasWallContact(){return !wallNormals.isEmpty();}
    }

    record Snapshot(long gameTime,int shipTier,float shipYaw,boolean shipAnchored,Vec3 localPos,
                    Vec3 wanted,Vec3 moved,Vec3 carryDelta,double serverCorrection,double recentMaxCorrection,
                    Source source,double vy,boolean onGround,String support,
                    String partName,String surfaceType,int resolutions,int passes){}

    private static volatile boolean watching;
    private static volatile boolean logging;
    private static Trace observed;
    private static long observedAt;
    private static Trace latest;
    private static long latestAt;
    private static Vec3 tickCarry=Vec3.ZERO;
    private static long tickCarryAt=-1;
    private static double tickCorrection;
    private static long tickCorrectionAt=-1;
    private static double peakCorrection;
    private static long peakCorrectionAt=-1;
    private static int tickResolutions;
    private static int tickPasses;
    private static long tickCountTime=-1;
    private static Source lastSource=Source.NONE;

    private ShipMotion(){}

    static boolean isVanillaQuery(Entity mover){return VANILLA_QUERY.get()==mover;}
    static void watch(boolean value){
        watching=value;
        if(!value && !logging)clearDiagnostics();
    }
    static void setLogging(boolean value){
        logging=value;
        if(!value && !watching)clearDiagnostics();
    }
    private static void clearDiagnostics(){
        observed=null;latest=null;tickCarry=Vec3.ZERO;tickCorrection=0;peakCorrection=0;
        tickResolutions=0;tickPasses=0;lastSource=Source.NONE;
    }
    private static boolean diagnosticsActive(){return watching || logging;}

    static Trace observed(Player player){
        return observed!=null && observed.player()==player && player.level().getGameTime()-observedAt<=6?observed:null;
    }

    static Snapshot snapshot(Player player){
        if(player==null || player.level()==null)return null;
        long now=player.level().getGameTime();
        var ship=nearestShip(player);
        Vec3 local=ship!=null?ship.deckPose().local(player.position()):Vec3.ZERO;
        var trace=latest!=null && latest.player()==player && now-latestAt<=1?latest:null;
        var wanted=trace!=null?trace.wanted():Vec3.ZERO;
        var moved=trace!=null?trace.moved():Vec3.ZERO;
        var carry=now-tickCarryAt<=1?tickCarry:Vec3.ZERO;
        double corr=now-tickCorrectionAt<=1?tickCorrection:0;
        double peak=now-peakCorrectionAt<=40?peakCorrection:0;
        int res=now-tickCountTime<=1?tickResolutions:0;
        int passes=now-tickCountTime<=1?tickPasses:0;
        String support=determineSupport(player,ship);
        String partName="none";
        String surfaceType="NONE";
        var hitTrace=trace!=null && trace.contact()!=null?trace:observed(player);
        if(hitTrace!=null && hitTrace.contact()!=null){
            partName=hitTrace.contact().part().name();
            surfaceType=hitTrace.contact().part().type().name();
        }
        Source src=now-tickCorrectionAt<=1?Source.SERVER_CORR
            :trace!=null?trace.source()
            :now-tickCarryAt<=1?Source.CARRY:lastSource;
        return new Snapshot(now,ship!=null?ship.tier():0,ship!=null?ship.getYRot():0f,
            ship!=null && ship.anchored(),local,wanted,moved,carry,corr,peak,src,
            player.getDeltaMovement().y,player.onGround(),support,partName,surfaceType,res,passes);
    }

    private static FishingShip nearestShip(Player player){
        if(!OceanMaterials.ocean(player.level()))return null;
        if(player.getVehicle() instanceof FishingShip ship)return ship;
        FishingShip best=null;
        double bestDist=Double.POSITIVE_INFINITY;
        for(var ship:player.level().getEntitiesOfClass(FishingShip.class,
            ShipCollision.search(player.getBoundingBox(),ShipDeck.DECK_SEARCH_HEIGHT),FishingShip::isAlive)){
            if(ship.supports(player,ship.deckPose()))return ship;
            double d=ship.distanceToSqr(player);
            if(d<bestDist){best=ship;bestDist=d;}
        }
        return best;
    }

    private static String determineSupport(Player player,FishingShip ship){
        if(player.getVehicle() instanceof FishingShip)return "ship_seat";
        if(ship!=null && ship.supports(player,ship.deckPose()))return "ship_deck";
        if(player.onGround())return "world_block";
        return player.isInWater()?"water":"air";
    }

    public static Vec3 moveWithCollision(Entity entity,Vec3 requested){
        if(entity instanceof ItemEntity item){
            var itemMoved=collideItem(item,requested);
            if(itemMoved!=null)return itemMoved;
        }
        var result=collide(entity,requested);
        if(result!=null)return result;
        var vanilla=entity.collide(requested);
        if(diagnosticsActive() && entity instanceof Player p && p.level().isClientSide && p.isLocalPlayer()){
            bumpTickStats(p.level().getGameTime(),0,0);
            if(lastSource==Source.NONE)lastSource=Source.VANILLA;
        }
        return vanilla;
    }

    /** Continuous oriented deck collision for dropped items so they rest smoothly without upper-deck bouncing. */
    static Vec3 collideItem(ItemEntity item,Vec3 requested){
        if(item.noPhysics || !OceanMaterials.ocean(item.level()))return null;
        var body=item.getBoundingBox();
        double horizontal=requested.horizontalDistance();
        var area=body.expandTowards(requested).inflate(horizontal+ShipSweep.EPS,0.06,horizontal+ShipSweep.EPS);
        var parts=ShipCollision.sweepParts(item,area);
        if(parts.isEmpty())return null;
        if(requested.lengthSqr()<ShipSweep.EPS*ShipSweep.EPS)return Vec3.ZERO;

        List<VoxelShape> entities;
        VANILLA_QUERY.set(item);
        try{entities=item.level().getEntityCollisions(item,area);}
        finally{VANILLA_QUERY.remove();}

        var y=ShipSweep.vertical(parts,body,requested.y);
        double dy=Entity.collideBoundingBox(item,y.motion(),body,item.level(),entities).y;
        var current=body.move(0,dy,0);
        var flat=new Vec3(requested.x,0,requested.z);
        var ship=ShipSweep.horizontal(parts,current,flat);
        var allowed=Entity.collideBoundingBox(item,ship.motion(),current,item.level(),entities);
        if(allowed.distanceToSqr(ship.motion())>ShipSweep.EPS*ShipSweep.EPS){
            var combined=ShipSweep.horizontal(parts,current,allowed);
            if(combined.motion().distanceToSqr(allowed)>ShipSweep.EPS*ShipSweep.EPS){
                var clipped=Entity.collideBoundingBox(item,combined.motion(),current,item.level(),entities);
                allowed=clipped.distanceToSqr(combined.motion())<=ShipSweep.EPS*ShipSweep.EPS?clipped:Vec3.ZERO;
            }
        }
        return allowed.add(0,dy,0);
    }

    /** Returns null outside the sweep, letting Entity.collide execute unchanged. */
    public static Vec3 collide(Entity entity,Vec3 requested){
        LAST_SWEEP.remove();
        if(!(entity instanceof Player player) || player.isSpectator() || player.isPassenger()
            || !OceanMaterials.ocean(player.level()))return null;
        var body=player.getBoundingBox();
        double step=effectiveStepHeight(player);
        double horizontal=requested.horizontalDistance();
        var area=body.expandTowards(requested).expandTowards(0,step,0).inflate(horizontal+ShipSweep.EPS,ShipSweep.EPS,horizontal+ShipSweep.EPS);
        var parts=ShipCollision.sweepParts(player,area);
        if(parts.isEmpty())return null;
        if(requested.lengthSqr()<ShipSweep.EPS*ShipSweep.EPS)return Vec3.ZERO;

        List<VoxelShape> entities;
        VANILLA_QUERY.set(player);
        try{entities=player.level().getEntityCollisions(player,area);}
        finally{VANILLA_QUERY.remove();}

        var result=collision(player,entities,parts,body,requested);
        var moved=result.motion();
        Source source=Source.SWEEP;
        int totalPasses=result.passes();

        if(step>0 && (player.onGround() || requested.y<0 && moved.y!=requested.y)
            && moved.subtract(requested).horizontalDistanceSqr()>ShipSweep.EPS*ShipSweep.EPS){
            var up=collision(player,entities,parts,body,new Vec3(0,step,0));
            if(up.motion().y>ShipSweep.EPS){
                var raised=body.move(up.motion());
                var across=collision(player,entities,parts,raised,new Vec3(requested.x,0,requested.z));
                totalPasses+=across.passes();
                // Require genuine horizontal progress beyond numerical noise before committing a step-up.
                if(across.motion().horizontalDistanceSqr()>moved.horizontalDistanceSqr()+STEP_MIN_GAIN){
                    var down=collision(player,entities,parts,raised.move(across.motion()),new Vec3(0,requested.y-up.motion().y,0));
                    var stepped=up.motion().add(across.motion()).add(down.motion());
                    // Never allow automatic step-up to climb onto a bulwark railing.
                    boolean landedOnBulwark=down.contact()!=null && down.contact().part().type()==ShipDeck.SurfaceType.BULWARK
                        && down.contact().part().bounds().getYsize()>0.30;
                    if(!landedOnBulwark){
                        moved=stepped;
                        var stepContact=across.contact()!=null?across.contact():down.contact();
                        var stepContacts=across.contacts().isEmpty()?down.contacts():across.contacts();
                        result=new Result(moved,stepContact,stepContacts,across.wallNormals(),
                            across.blockContact() || down.blockContact(),totalPasses);
                        source=Source.STEP;
                    }
                }
            }
        }
        var trace=new Trace(player,player.position(),requested,moved,result.contact(),result.contacts(),
            result.wallNormals(),result.blockContact(),source,totalPasses);
        LAST_SWEEP.set(trace);
        if(diagnosticsActive() && player.level().isClientSide && player.isLocalPlayer()){
            long now=player.level().getGameTime();
            bumpTickStats(now,1,totalPasses);
            lastSource=source;
            latest=trace;
            latestAt=now;
            if(trace.contact()!=null && (trace.hasWallContact() || observed(player)==null || !observed.hasWallContact())){
                observed=trace;
                observedAt=now;
            }
        }
        return moved;
    }

    // Vanilla ServerPlayer sets maxUpStep to 1.0f (vs LocalPlayer's 0.6f) for network lag tolerance.
    // Using 1.0f in ship sweeps lets the server auto-step onto 0.61..0.99 bulwarks and furniture that the client blocks.
    private static double effectiveStepHeight(Player player){
        double step=player.getStepHeight();
        if(player instanceof ServerPlayer && Math.abs(player.maxUpStep()-1.0f)<1e-4f)
            return Math.max(0.0,step-0.4);
        return step;
    }

    private static void bumpTickStats(long now,int res,int passes){
        if(tickCountTime!=now){
            tickCountTime=now;
            tickResolutions=0;
            tickPasses=0;
        }
        tickResolutions+=res;
        tickPasses+=passes;
    }

    private static Result collision(Player player,List<VoxelShape> entities,List<ShipSweep.Part> parts,AABB body,Vec3 request){
        var y=ShipSweep.vertical(parts,body,request.y);
        double dy=Entity.collideBoundingBox(player,y.motion(),body,player.level(),entities).y;
        var current=body.move(0,dy,0);
        var flat=new Vec3(request.x,0,request.z);
        var ship=ShipSweep.horizontal(parts,current,flat);
        var allowed=Entity.collideBoundingBox(player,ship.motion(),current,player.level(),entities);
        boolean blockContact=allowed.distanceToSqr(ship.motion())>ShipSweep.EPS*ShipSweep.EPS;
        var contact=ship.contact();
        var contacts=new ArrayList<>(ship.contacts());
        int passes=ship.passes();
        if(blockContact){
            // A vanilla block may change the vector. Retest that vector against the oriented hull.
            var combined=ShipSweep.horizontal(parts,current,allowed);
            passes+=combined.passes();
            if(combined.motion().distanceToSqr(allowed)>ShipSweep.EPS*ShipSweep.EPS){
                var clipped=Entity.collideBoundingBox(player,combined.motion(),current,player.level(),entities);
                allowed=clipped.distanceToSqr(combined.motion())<=ShipSweep.EPS*ShipSweep.EPS?clipped:Vec3.ZERO;
            }
            if(contact==null)contact=combined.contact();
            contacts.addAll(combined.contacts());
        }
        var wallNormals=new ArrayList<Vec3>(3);
        for(var hit:contacts){
            var n=hit.normal();
            if(Math.abs(n.y)<ShipSweep.EPS){
                boolean dup=false;
                for(var existing:wallNormals)if(existing.dot(n)>0.9995){dup=true;break;}
                if(!dup)wallNormals.add(n);
            }
        }
        var finalContact=contact!=null?contact:Math.abs(dy-y.motion().y)<=ShipSweep.EPS?y.contact():null;
        return new Result(allowed.add(0,dy,0),finalContact,List.copyOf(contacts),List.copyOf(wallNormals),blockContact,passes);
    }

    // Vanilla normally zeros both world-axis velocities after contact with a rotated wall.
    // Project against all active wall normals so single walls slide and corners stop cleanly.
    public static void wallVelocity(Entity entity,double x,double y,double z){
        var trace=LAST_SWEEP.get();
        if(trace!=null && trace.player()==entity && !trace.blockContact() && trace.hasWallContact()){
            var constrained=ShipSweep.constrainVelocity(entity.getDeltaMovement(),trace.wallNormals());
            entity.setDeltaMovement(constrained.x,y,constrained.z);
        }else entity.setDeltaMovement(x,y,z);
    }

    // Invoked immediately after the packet's validated move. A small ship-plane rejection
    // commits the actual result instead of putting the server player inside the same wall.
    public static Vec3 packetPosition(ServerPlayer player,double x,double y,double z){
        var requested=new Vec3(x,y,z);
        var actual=player.position();
        var trace=LAST_SWEEP.get();
        LAST_SWEEP.remove();
        if(trace!=null && trace.player()==player && trace.hasWallContact() && !trace.blockContact()
            && requested.distanceToSqr(actual)<=.125*.125)return actual;
        return requested;
    }

    public static void packetMove(ServerPlayer player,MoverType type,Vec3 delta){
        LAST_SWEEP.remove();
        player.move(type,delta);
    }

    public static Iterable<VoxelShape> packetBlockCollisions(LevelReader level,Entity entity,AABB box){
        VANILLA_QUERY.set(entity);
        try{return level.getCollisions(entity,box);}
        finally{VANILLA_QUERY.remove();}
    }

    public static boolean packetCollision(boolean otherCollision,ServerPlayer player,AABB previous,double x,double y,double z){
        if(otherCollision || !OceanMaterials.ocean(player.level()) || player.isPassenger() || player.isSpectator())
            return otherCollision;
        var target=player.getBoundingBox().move(x-player.getX(),y-player.getY(),z-player.getZ()).deflate(1e-5);
        for(var part:ShipCollision.sweepParts(player,target))
            if(intersects(part,target) && !intersects(part,previous.deflate(1e-5)))return true;
        return false;
    }

    // Coremod hook on ClientPacketListener#handleMovePlayer to capture exact server position corrections.
    public static void clientServerCorrection(Player player,double x,double y,double z){
        if(diagnosticsActive() && player!=null && player.level()!=null && player.isLocalPlayer()){
            double dist=player.position().distanceTo(new Vec3(x,y,z));
            long now=player.level().getGameTime();
            tickCorrection=dist;
            tickCorrectionAt=now;
            if(now-peakCorrectionAt>40 || dist>=peakCorrection){
                peakCorrection=dist;
                peakCorrectionAt=now;
            }
            lastSource=Source.SERVER_CORR;
        }
        if(player!=null)player.setPos(x,y,z);
    }

    private static boolean intersects(ShipSweep.Part part,AABB box){
        return part.bottom()<box.maxY-ShipSweep.EPS && part.top()>box.minY+ShipSweep.EPS && part.overlaps(box);
    }

    static void carryPlayer(FishingShip ship,Player player,Vec3 delta){
        var before=player.position();
        ShipCollision.carry(ship,player,delta);
        var applied=player.position().subtract(before);
        if(player instanceof ServerPlayer server && server.connection!=null){
            server.connection.firstGoodX+=applied.x;
            server.connection.firstGoodY+=applied.y;
            server.connection.firstGoodZ+=applied.z;
            server.connection.lastGoodX+=applied.x;
            server.connection.lastGoodY+=applied.y;
            server.connection.lastGoodZ+=applied.z;
        }else if(diagnosticsActive() && player.level().isClientSide && player.isLocalPlayer()){
            long now=player.level().getGameTime();
            tickCarry=tickCarryAt==now?tickCarry.add(applied):applied;
            tickCarryAt=now;
            if(lastSource==Source.NONE)lastSource=Source.CARRY;
        }
    }
}

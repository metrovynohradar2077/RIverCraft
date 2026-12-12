package com.rivercraft.fishing;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class ShipStations {
    record Target(FishingShip ship,ShipDeck.Station station,Vec3 point){}
    record Aim(ShipDeck.Station station,double distance,Vec3 point){}
    private ShipStations(){}

    static Target aim(Player player){
        if(!OceanMaterials.ocean(player.level()) || player.isPassenger() || player.isSpectator()
            || !player.getMainHandItem().isEmpty())return null;
        var eye=player.getEyePosition();
        var end=eye.add(player.getLookAngle().scale(Math.min(player.getEntityReach(),6)));
        var block=player.level().clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        if(block.getType()!=HitResult.Type.MISS)end=block.getLocation();
        var area=ShipCollision.search(new net.minecraft.world.phys.AABB(eye,end),ShipDeck.DECK_SEARCH_HEIGHT);
        Target nearest=null;
        double distance=eye.distanceToSqr(end)+1e-6;
        for(var ship:player.level().getEntitiesOfClass(FishingShip.class,area,FishingShip::isAlive)){
            var pose=ship.deckPose();
            var from=pose.local(eye);
            var to=pose.local(end);
            var plan=ShipDeck.plan(ship.tier());
            var aim=pick(plan,ship.tier(),from,to,station->visible(ship,station));
            if(aim==null || aim.distance()>=distance)continue;
            nearest=new Target(ship,aim.station(),aim.point());
            distance=aim.distance();
        }
        return nearest;
    }

    static String validate(ShipDeck.Plan plan,int tier,ShipDeck.Station station,Vec3 localEye,Vec3 localHit,double reach){
        return validate(plan,tier,station,localEye,localHit,reach,s->true);
    }

    private static String validate(ShipDeck.Plan plan,int tier,ShipDeck.Station station,Vec3 localEye,Vec3 localHit,double reach,
                                   java.util.function.Predicate<ShipDeck.Station> visible){
        if(!station.available(plan,tier) || !finite(localHit)
            || !plan.stations().get(station.ordinal()).inflate(.025).contains(localHit))return "station_missed";
        if(localEye.distanceToSqr(localHit)>reach*reach)return "station_reach";
        // Extend slightly into the target so an exact surface hit is picked again.
        var zone=plan.stations().get(station.ordinal());
        var aim=pick(plan,tier,localEye,localHit.lerp(zone.getCenter(),.035),visible);
        return aim!=null && aim.station()==station?null:"station_blocked";
    }

    static void handle(ServerPlayer player,int id,int index,Vec3 localHit){
        if(!OceanMaterials.ocean(player.level())){Ships.oceanRequired(player);return;}
        if(!player.isAlive() || player.isSpectator() || player.isPassenger() || !player.getMainHandItem().isEmpty()){
            player.displayClientMessage(Ships.msg("station_hands"),true);return;
        }
        if(!(player.serverLevel().getEntity(id) instanceof FishingShip ship) || !ship.isAlive()
            || index<0 || index>=ShipDeck.Station.values().length){
            player.displayClientMessage(Ships.msg("station_missed"),true);return;
        }
        var station=ShipDeck.Station.values()[index];
        if (!visible(ship,station)) {
            player.displayClientMessage(Ships.msg("cabin_module"),true);
            return;
        }
        var eye=player.getEyePosition();
        var pose=ship.deckPose();
        String problem=validate(ShipDeck.plan(ship.tier()),ship.tier(),station,pose.local(eye),localHit,
            Math.min(6,player.getEntityReach())+.25,s->visible(ship,s));
        if(problem==null){
            var to=pose.world(localHit);
            var block=player.level().clip(new ClipContext(eye,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if(block.getType()!=HitResult.Type.MISS && block.getLocation().distanceToSqr(eye)+1e-5<to.distanceToSqr(eye))
                problem="station_blocked";
        }
        if(problem==null)ship.useStation(player,station);
        else player.displayClientMessage(Ships.msg(problem),true);
    }

    private static boolean finite(Vec3 p){return Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z);}

    static Aim pick(ShipDeck.Plan plan,int tier,net.minecraft.world.phys.Vec3 from,net.minecraft.world.phys.Vec3 to){
        return pick(plan,tier,from,to,s->true);
    }

    static boolean visible(FishingShip ship,ShipDeck.Station station) {
        return switch (station) {
            case SONAR -> ship.has(Ships.Rig.SONAR);
            case WELL -> ship.has(Ships.Rig.WELL);
            default -> true;
        };
    }

    private static Aim pick(ShipDeck.Plan plan,int tier,Vec3 from,Vec3 to,
                            java.util.function.Predicate<ShipDeck.Station> visible) {
        Aim nearest=null;
        double limit=from.distanceToSqr(to)+1e-6;
        for(var part:plan.solid()){
            var hit=part.bounds().clip(from,to);
            if(hit.isPresent())limit=Math.min(limit,from.distanceToSqr(hit.get())+1e-6);
        }
        for(var station:ShipDeck.Station.values()){
            if(!station.available(plan,tier) || !visible.test(station))continue;
            var zone=plan.stations().get(station.ordinal());
            var hit=zone.clip(from,to);
            if(hit.isEmpty() && station.boardingSide()!=0 && zone.contains(from)
                && (to.x-from.x)*station.boardingSide()<0)hit=java.util.Optional.of(from);
            if(hit.isEmpty())continue;
            double distance=from.distanceToSqr(hit.get());
            if(distance<limit){
                nearest=new Aim(station,distance,hit.get());
                limit=distance;
            }
        }
        return nearest;
    }
}

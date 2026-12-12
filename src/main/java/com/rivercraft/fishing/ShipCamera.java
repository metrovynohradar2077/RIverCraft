package com.rivercraft.fishing;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,value=Dist.CLIENT)
public final class ShipCamera {
    private static FishingShip followed;
    private static Vec3 smoothOffset;
    private static long lastFrame;
    private ShipCamera() {}

    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void poseSleeper(net.minecraftforge.client.event.RenderLivingEvent.Pre<?,?> event){
        if(event.getEntity().getPose()==net.minecraft.world.entity.Pose.SLEEPING
            && event.getEntity().getVehicle() instanceof FishingShip ship && ship.isResting(event.getEntity()))
            ship.renderRestingRider();
    }

    @SubscribeEvent
    public static void chase(ViewportEvent.ComputeCameraAngles event) {
        var minecraft = Minecraft.getInstance();
        var camera = event.getCamera();
        var rider = camera.getEntity();
        if(rider.getVehicle() instanceof FishingShip bedShip && bedShip.isResting(rider)){
            followed=null;
            float partial=(float)event.getPartialTick();
            float heading=Mth.rotLerp(partial,bedShip.yRotO,bedShip.getYRot());
            var pose=new ShipDeck.Pose(bedShip.getPosition(partial),heading);
            var head=bedShip.restHead(rider);
            var point=pose.world(minecraft.options.getCameraType().isFirstPerson()
                ?head.add(0,.19,0):new Vec3(-.08,head.y+1.32,head.z+.28));
            camera.setPosition(point.x,point.y,point.z);
            if(minecraft.options.getCameraType().isFirstPerson()){
                event.setYaw(heading+180);
                event.setPitch(-30);
            }else{
                var look=pose.world(head.add(0,.1,-.55)).subtract(point);
                event.setYaw((float)(Math.atan2(-look.x,look.z)*Mth.RAD_TO_DEG));
                event.setPitch((float)(-Math.atan2(look.y,look.horizontalDistance())*Mth.RAD_TO_DEG));
            }
            return;
        }
        if (!(rider instanceof net.minecraft.world.entity.player.Player player)
            || minecraft.options.getCameraType().isFirstPerson()){
            followed=null;
            return;
        }
        var ship=ShipCollision.supporting(player);
        if(ship==null){followed=null;return;}
        var position=camera.getPosition();
        if(ship.getControllingPassenger()!=player || minecraft.options.getCameraType()!=CameraType.THIRD_PERSON_BACK){
            followed=null;
            // Vanilla shortens the camera arm against blocks. Check moving cabin walls too.
            var eye=player.getEyePosition((float)event.getPartialTick());
            var shipPose=ship.deckPose();
            var start=shipPose.local(eye);
            var end=shipPose.local(position);
            Vec3 closest=null;
            for(var piece:ShipDeck.plan(ship.tier()).solid()){
                var hit=piece.bounds().inflate(.08).clip(start,end);
                if(hit.isPresent() && (closest==null || start.distanceToSqr(hit.get())<start.distanceToSqr(closest)))
                    closest=hit.get();
            }
            if(closest!=null){
                var safe=shipPose.world(closest).add(eye.subtract(position).normalize().scale(.06));
                camera.setPosition(safe.x,safe.y,safe.z);
            }
            return;
        }

        float partial=(float)event.getPartialTick();
        float heading=Mth.rotLerp(partial,ship.yRotO,ship.getYRot());
        var plan=ShipDeck.plan(ship.tier());
        var pose=new ShipDeck.Pose(ship.getPosition(partial),heading);
        var focus=pose.world(new Vec3(0,ShipDeck.floor(ship.tier())+1.03,plan.halfLength()*.60));
        float orbit=Mth.clamp(Mth.wrapDegrees(camera.getYRot()-heading),-96f,96f);
        double distance=plan.halfLength()+3.6;
        var localOffset=new Vec3(plan.halfWidth()*.43,ship.tier()==1?3.6:plan.mastTop()+.7,-distance)
            .yRot(-orbit*Mth.DEG_TO_RAD);
        var desired=pose.world(localOffset).subtract(focus);
        long now=System.nanoTime();
        if(followed!=ship){
            followed=ship;
            smoothOffset=position.subtract(focus);
            lastFrame=now;
        }
        double elapsed=Mth.clamp((now-lastFrame)*1e-9,0,.10);
        lastFrame=now;
        smoothOffset=smoothOffset.lerp(desired,1-Math.exp(-elapsed*10));
        double visible=1;
        for (double dx : new double[]{-.12, .12}) {
            for (double dz : new double[]{-.12, .12}) {
                var start=focus.add(dx,.10,dz);
                var hit = rider.level().clip(new ClipContext(start, start.add(smoothOffset),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, rider));
                if (hit.getType() != HitResult.Type.MISS) {
                    visible=Math.min(visible,Math.max(0,(hit.getLocation().distanceTo(start)-.18)/Math.max(.18,smoothOffset.length())));
                }
            }
        }
        var point=focus.add(smoothOffset.scale(visible));
        camera.setPosition(point.x,point.y,point.z);
        var look=focus.subtract(point);
        if(look.lengthSqr()<.01)return;
        event.setYaw((float)(Math.atan2(-look.x,look.z)*Mth.RAD_TO_DEG));
        event.setPitch((float)(-Math.atan2(look.y,look.horizontalDistance())*Mth.RAD_TO_DEG));
    }
}

package com.rivercraft.fishing;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

/** Exercises the handlers used by the packets, with real ServerPlayer and ship instances. */
@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class ShipInteractionGameTests {
    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void shipInteractions(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(4000,0,4000).atY(142);
        for(int cx=-3;cx<=3;cx++)for(int cz=-3;cz<=3;cz++)level.getChunkAt(origin.offset(cx*16,0,cz*16));
        var connection=new Connection(PacketFlow.SERVERBOUND);
        var channel=new EmbeddedChannel(connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        var player=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"ship-interaction"));
        new ServerGamePacketListenerImpl(level.getServer(),connection,player);
        player.setPos(origin.getX()+.5,origin.getY()+1.05,origin.getZ()-1.0);
        level.addNewPlayer(player);
        var campaignTeam=CampaignWorldData.get(level.getServer()).ensureTeam(player);
        campaignTeam.rights=4;
        campaignTeam.victoryCommitted=true;
        try{
            for(var cell:BlockPos.betweenClosed(origin.offset(-43,-1,-43),origin.offset(43,0,43)))
                level.setBlock(cell,ForgottenOcean.SEA.get().defaultBlockState(),2);
            float[] angles={0,37,123,263};
            for(int tier=1;tier<=4;tier++){
                var kit=(ShipKit)Ships.kit(tier);
                var stack=new ItemStack(kit);
                var token=UUID.randomUUID();
                var packed=new CompoundTag();
                packed.putInt("Tier",tier);
                packed.putUUID("Captain",player.getUUID());
                if(tier>=2){packed.putInt("Flag",ShipFlags.COUNT);packed.putBoolean("AutoWell",true);}
                ShipPacking.get(player).put(token,packed);
                stack.getOrCreateTag().putUUID(ShipPacking.KEY,token);
                player.getInventory().setItem(player.getInventory().selected,stack);
                var surface=origin.offset(0,0,1);
                var facing=Vec3.directionFromRotation(0,angles[tier-1]);
                var stand=new Vec3(surface.getX()+.5-facing.x*2.5,origin.getY()+1.05,surface.getZ()+.5-facing.z*2.5);
                player.setPos(stand.x,stand.y,stand.z);
                kit.launchClick(player,stack,surface,surface.getX()+.5,surface.getZ()+.5,angles[tier-1]);
                var ships=level.getEntitiesOfClass(FishingShip.class,new AABB(origin).inflate(43),s->s.isOwnedBy(player));
                test.assertTrue(stack.isEmpty()&&ships.size()==1,
                    "First launch must consume exactly one item (tier="+tier+", count="+stack.getCount()+", ships="+ships.size()+")");
                var ship=ships.get(0);
                try{
                    test.assertTrue(ship.tier()==tier
                        && Math.abs(net.minecraft.util.Mth.wrapDegrees(ship.getYRot()-angles[tier-1]))<.01f,
                        "Launched pose differs for tier "+tier);
                    var plan=ShipDeck.plan(tier);
                    reposition(player,ship,new Vec3(plan.halfWidth()+.88,.06,0));
                    interact(test,player,ship,ShipDeck.Station.BOARD_STARBOARD);
                    test.assertTrue(ship.supports(player,ship.deckPose()),"Ladder must land on deck on first click");
                    var chair=plan.bench();
                    reposition(player,ship,new Vec3(chair.x*.55,ShipDeck.floor(ship.tier())+.025,chair.z-.12));
                    interact(test,player,ship,ShipDeck.Station.BENCH);
                    test.assertTrue(player.getVehicle()==ship && ship.getControllingPassenger()==null,"Bench slot must remain a passenger");
                    player.setShiftKeyDown(true);
                    player.stopRiding();
                    var stoodLocal=ship.deckPose().local(player.position());
                    test.assertTrue(Math.abs(stoodLocal.y-ShipDeck.floor(ship.tier()))<.06
                        && player.getPose()==net.minecraft.world.entity.Pose.STANDING
                        && Math.abs(player.getEyeHeight()-1.62f)<.02f,
                        "Standing up from chair left player low or crouched on T"+tier+" local="+stoodLocal+" pose="+player.getPose());
                    // Simulate sub-sole deck rounding (-0.002) after releasing Shift: standing pose must still succeed without jumping.
                    player.setPos(player.getX(),ship.getY()+ShipDeck.floor(ship.tier())-.002,player.getZ());
                    test.assertTrue(level.noCollision(player,player.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                        .makeBoundingBox(player.position()).deflate(1e-7)),
                        "Micro sub-deck rounding blocked Pose.STANDING on T"+tier);
                    var helm=plan.helm();
                    reposition(player,ship,new Vec3(helm.x+.48,ShipDeck.floor(ship.tier())+.025,helm.z+.27));
                    interact(test,player,ship,ShipDeck.Station.HELM);
                    test.assertTrue(ship.getControllingPassenger()==player,"First helm click must take control");
                    player.stopRiding();
                    var hold=plan.stations().get(ShipDeck.Station.HOLD.ordinal()).getCenter();
                    reposition(player,ship,tier>=3?lowerApproach(hold):new Vec3(0,ShipDeck.floor(tier)+.025,hold.z-(tier==1?.72:0)));
                    interact(test,player,ship,ShipDeck.Station.HOLD);
                    test.assertTrue(player.containerMenu instanceof ShipMenu menu && menu.ship==ship,"Hold opens live menu");
                    var cargo=(ShipMenu)player.containerMenu;
                    test.assertTrue(cargo.view==ShipMenu.View.HOLD && cargo.boundary==ship.cargo()
                        && !cargo.packAllowed && !cargo.clickMenuButton(player,ShipMenu.AUTO_WELL),
                        "Cargo screen exposes controls or noncargo slots");
                    cargo.broadcastChanges();
                    test.assertTrue(cargo.freeCargo()==ship.cargo(),"Wrong empty-cargo counter");
                    test.assertTrue(ship.getEntityData().get(FishingShip.CHESTS)==1,"Hold lid was not opened");
                    ((ShipMenu)player.containerMenu).slots.get(0).set(new ItemStack(Items.IRON_INGOT,4));
                    player.closeContainer();
                    test.assertTrue(ship.getEntityData().get(FishingShip.CHESTS)==0,"Hold lid did not close");
                    if (tier >= 2) {
                        test.assertTrue(ship.getEntityData().get(FishingShip.FLAG)==ShipFlags.COUNT && ship.autoWell,
                            "Packed flag and well setting were lost at deployment");
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.CHART);
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.REPAIR);
                        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.WELL.item.get()));
                        ship.hold.setItem(FishingShip.RIG+1,new ItemStack(Ships.Rig.SONAR.item.get()));
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.WELL);
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.SONAR);
                        var station=ShipDeck.Station.RACK;
                        var rack=plan.furniture(station).getCenter();
                        reposition(player,ship,new Vec3(rack.x*.38,ShipDeck.floor(ship.tier())+.025,rack.z));
                        interact(test,player,ship,station);
                        test.assertTrue(player.containerMenu instanceof ShipMenu menu
                            && menu.view==ShipMenu.View.RACK && menu.boundary==33 && menu.packAllowed
                            && menu.getSlot(0).getContainerSlot()==FishingShip.RIG
                            && ship.hold.getItem(0).getCount()==4,"Rack exposed cargo or lost the hold contents");
                        player.closeContainer();
                    }
                    if(tier>=3){
                        var chest=plan.stations().get(ShipDeck.Station.CABIN_CHEST.ordinal()).getCenter();
                        reposition(player,ship,lowerApproach(chest));
                        interact(test,player,ship,ShipDeck.Station.CABIN_CHEST);
                        test.assertTrue(player.containerMenu instanceof ShipMenu menu && menu.slots.get(0).getItem().getCount()==4,
                            "Both chests must see one inventory");
                        var second = new ShipMenu(75,player.getInventory(),ship,null,false,1);
                        test.assertTrue(second.slots.get(0).getItem().getCount() == 4,"Second viewer must see the live hold");
                        player.closeContainer();
                        test.assertTrue(ship.getEntityData().get(FishingShip.CHESTS)==2,"Closing one view closed the lid for the other");
                        second.removed(player);
                        test.assertTrue(ship.getEntityData().get(FishingShip.CHESTS)==0,"Cabin lid stayed open");
                        reposition(player,ship,new Vec3(0,ShipDeck.floor(ship.tier())+.025,ShipDeck.upperLandingZ(tier)));
                        interact(test,player,ship,ShipDeck.Station.HATCH);
                        test.assertTrue(Math.abs(ship.deckPose().local(player.position()).y-(ShipDeck.HOLD_FLOOR+.025))<.02,
                            "Cabin ladder did not reach the lower hold");
                        interact(test,player,ship,ShipDeck.Station.HATCH);
                        test.assertTrue(Math.abs(ship.deckPose().local(player.position()).y-(ShipDeck.floor(ship.tier())+.025))<.02,
                            "Hold ladder did not return to the upper deck");
                        reposition(player,ship,new Vec3(0,ShipDeck.floor(ship.tier())+.025,plan.mastZ()-.72));
                        interact(test,player,ship,ShipDeck.Station.CROWS_NEST);
                        test.assertTrue(Math.abs(ship.deckPose().local(player.position()).y-(ShipDeck.crowsNestTop(tier)+.025))<.02
                            && ship.supports(player,ship.deckPose()),"Mast ladder did not reach walkable crow's nest");
                        interactAt(test,player,ship,ShipDeck.Station.CROWS_NEST,new Vec3(0,ShipDeck.crowsNestTop(tier)+.80,plan.mastZ()-.24));
                        test.assertTrue(Math.abs(ship.deckPose().local(player.position()).y-(ShipDeck.floor(ship.tier())+.025))<.02,
                            "Mast ladder did not return from crow's nest to upper deck");
                        checkDeckTransport(test,player,ship);
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.GALLEY);
                        exerciseCabinStation(test,player,ship,ShipDeck.Station.JOURNAL);
                        for (double z = -6.65+ShipDeck.cabinShift(tier); z < -3.4+ShipDeck.cabinShift(tier); z += .25) {
                            var walkway = new AABB(-.30,ShipDeck.floor(ship.tier())+.03,z-.03,.30,ShipDeck.floor(ship.tier())+1.83,z+.03);
                            test.assertTrue(plan.solid().stream().noneMatch(piece->piece.bounds().intersects(walkway)),
                                "New furniture obstructs the cabin aisle at "+z);
                        }
                        for(float angle:new float[]{0,49,-107}){
                            ship.setYRot(angle);
                            exerciseCabinStation(test,player,ship,ShipDeck.Station.CHART);
                            exerciseCabinStation(test,player,ship,ShipDeck.Station.GALLEY);
                            exerciseCabinStation(test,player,ship,ShipDeck.Station.JOURNAL);
                        }
                    }
                    // Closing the crafting screen can return ingredients to the active hotbar slot.
                    // The preceding fixture interactions intentionally require an empty main hand.
                    if(tier>=2)exerciseWorkbench(test,player,ship);
                    var duplicate=new ItemStack(kit);
                    duplicate.getOrCreateTag().putUUID(ShipPacking.KEY,token);
                    player.getInventory().setItem(player.getInventory().selected,duplicate);
                    player.setPos(stand.x,stand.y,stand.z);
                    kit.launchClick(player,duplicate,surface,surface.getX()+.5,surface.getZ()+.5,angles[tier-1]);
                    test.assertTrue(duplicate.getCount()==1 && ShipPacking.get(player).take(token)==null,"Token replay");
                    if(tier==4)exerciseFlagshipPacking(test,player,ship,kit,surface,stand,angles[tier-1]);
                }finally{player.closeContainer();player.stopRiding();ship.discard();}
            }
            test.succeed();
        }finally{
            level.removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
            channel.finishAndReleaseAll();
        }
    }

    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void captainsRest(GameTestHelper test) {
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var water=test.absolutePos(new BlockPos(1,2,1)).offset(4000,0,4000).atY(145);
        level.getChunkAt(water);
        for(var cell:BlockPos.betweenClosed(water.offset(-8,-2,-10),water.offset(8,0,10)))
            level.setBlockAndUpdate(cell,ForgottenOcean.SEA.get().defaultBlockState());
        var ship=Ships.TYPE.get().create(level);
        ship.upgrade();ship.upgrade();
        ship.setYRot(73);
        ship.prepareLaunch(water.getX()+.5,water.getY()+1,water.getZ()+.5);
        test.assertTrue(level.addFreshEntity(ship),"Could not spawn rest-test vessel");
        var a=new RestPlayer(level,"resting-captain");
        var b=new RestPlayer(level,"second-crew");
        try{
            var bed=ShipDeck.plan(3).furniture(ShipDeck.Station.BED);
            var aisle=new Vec3(-.52,ShipDeck.HOLD_FLOOR+.025,bed.getCenter().z);
            reposition(a.player,ship,aisle);
            interact(test,a.player,ship,ShipDeck.Station.BED);
            test.assertTrue(!a.player.isPassenger(),"Bed accepted an unanchored vessel");
            ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
            ship.toggleAnchor();
            interact(test,a.player,ship,ShipDeck.Station.BED);
            test.assertTrue(a.player.getVehicle()==ship && ship.isResting(a.player) && a.player.hasPose(net.minecraft.world.entity.Pose.SLEEPING)
                && a.player.getSleepingPos().isEmpty() && ship.getControllingPassenger()==null,"Custom berth did not synchronize through passenger and pose");
            reposition(b.player,ship,aisle.add(0,0,.55));
            interact(test,b.player,ship,ShipDeck.Station.BED);
            test.assertTrue(!b.player.isPassenger(),"Second player occupied the same bed");
            var secondBed=ShipDeck.plan(3).furniture(ShipDeck.Station.BED_2);
            reposition(b.player,ship,new Vec3(.52,ShipDeck.HOLD_FLOOR+.025,secondBed.getCenter().z));
            interact(test,b.player,ship,ShipDeck.Station.BED_2);
            test.assertTrue(b.player.getVehicle()==ship && ship.isResting(b.player) && ship.isResting(a.player),
                "Second lower-deck berth did not accept an independent sleeper");
            b.player.stopRiding();
            a.player.stopRiding();
            test.assertTrue(!ship.isResting(a.player) && a.player.getForcedPose()==null
                && ship.supports(a.player,ship.deckPose()),"Manual wake failed to restore standing on the deck");
            reposition(a.player,ship,aisle);
            test.assertTrue(ship.beginRest(a.player),"Berth remained occupied after wake");
            FishingShip.restLogout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(a.player));
            test.assertTrue(!a.player.isPassenger() && a.player.getForcedPose()==null,"Logout left player or berth sleeping");
            reposition(a.player,ship,aisle);
            test.assertTrue(ship.beginRest(a.player),"Could not rest after logout cleanup");
            ship.owner=a.player.getUUID();
            test.assertTrue(!ShipPacking.pack(a.player,ship) && ship.isAlive(),"Packing accepted an occupied bed");
            ship.discard();
            test.assertTrue(!a.player.isPassenger() && a.player.getForcedPose()==null,"Removing ship left player in sleeping pose");
        }finally{
            ship.discard();
            a.close();b.close();
        }
        test.succeed();
    }

    private static final class RestPlayer implements AutoCloseable {
        final ServerPlayer player;
        final EmbeddedChannel channel;
        int positionCorrections;
        RestPlayer(ServerLevel level,String name){
            var connection=new Connection(PacketFlow.SERVERBOUND);
            channel=new EmbeddedChannel(connection);
            connection.setProtocol(ConnectionProtocol.PLAY);
            player=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),name));
            new ServerGamePacketListenerImpl(level.getServer(),connection,player){
                @Override public void teleport(double x,double y,double z,float yaw,float pitch){
                    positionCorrections++;
                    super.teleport(x,y,z,yaw,pitch);
                }
            };
            level.addNewPlayer(player);
        }
        @Override public void close(){
            player.serverLevel().removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
            channel.finishAndReleaseAll();
        }
    }

    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void liveShipCollisions(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(5600,0,5600).atY(145);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)level.getChunkAt(origin.offset(x*16,0,z*16));
        try(var crew=new RestPlayer(level,"collision-probe")){
            var player=crew.player;
            for(int tier=1;tier<=4;tier++){
                var ship=Ships.TYPE.get().create(level);
                while(ship.tier()<tier)ship.upgrade();
                ship.prepareLaunch(origin.getX()+.5,origin.getY()+.88,origin.getZ()+.5);
                test.assertTrue(level.addFreshEntity(ship),"Could not spawn collision-test ship");
                try{
                    var plan=ShipDeck.plan(tier);
                    double deck=ShipDeck.floor(tier);
                    for(float yaw:new float[]{0,37,121}){
                        ship.setYRot(yaw);
                        verifyLiveFloor(test,player,ship,new Vec3(-1.0,deck,.25));
                        if(tier>=3)verifyLiveFloor(test,player,ship,new Vec3(0,ShipDeck.HOLD_FLOOR,1.35));
                        // Approach solid planking laterally, using the vanilla movement sweep.
                        double width=plan.halfWidth();
                        int side=tier==2?1:-1;
                        double start=width-.96;
                        // Use the clear side of the cutter, away from the equipment rack.
                        reposition(player,ship,new Vec3(side*start,deck+.002,tier==1?.90:1.23));
                        // Test a wall contact without vanilla's automatic step-up onto the rail.
                        player.setOnGround(false);
                        var pose=ship.deckPose();
                        var delta=pose.world(new Vec3(side,0,0)).subtract(pose.origin());
                        player.move(net.minecraft.world.entity.MoverType.SELF,delta);
                        var local=pose.local(player.position());
                        test.assertTrue(side*local.x<width-.10 && side*local.x>start+.055,
                            "Hull should stop a lateral sweep at tier "+tier+" heading "+yaw+" actual "+local);
                    }
                }finally{ship.discard();}
            }
        }
        test.succeed();
    }

    private static void verifyLiveFloor(GameTestHelper test,ServerPlayer player,FishingShip ship,Vec3 floor){
        reposition(player,ship,floor.add(0,.17,0));
        var probe=player.getBoundingBox().expandTowards(0,-.35,0);
        test.assertTrue(!player.level().getEntityCollisions(player,probe).isEmpty(),"Forge collision hook returned no deck");
        player.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.35,0));
        test.assertTrue(Math.abs(ship.deckPose().local(player.position()).y-floor.y)<.006 && player.onGround(),
            "Vanilla movement did not land on the ship floor at tier "+ship.tier());
    }

    @GameTest(template="tidal_pool",timeoutTicks=275)
    public static void sustainedWallContact(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(5850,0,5850).atY(147);
        level.getChunkAt(origin);
        for(var cell:BlockPos.betweenClosed(origin.offset(-3,-1,-3),origin.offset(3,0,3)))
            level.setBlock(cell,ForgottenOcean.SEA.get().defaultBlockState(),2);
        var ship=Ships.TYPE.get().create(level);
        while(ship.tier()<4)ship.upgrade();
        ship.setYRot(37);
        ship.prepareLaunch(origin.getX()+.5,origin.getY()+.88,origin.getZ()+.5);
        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
        ship.toggleAnchor();
        test.assertTrue(level.addFreshEntity(ship),"Could not spawn flagship for pressure test");
        var upper=new RestPlayer(level,"wall-upper");
        var lower=new RestPlayer(level,"wall-lower");
        var crew=java.util.List.of(upper,lower);
        double width=ShipDeck.plan(4).halfWidth();
        for(int i=0;i<crew.size();i++){
            var player=crew.get(i).player;
            player.setNoGravity(true);
            reposition(player,ship,new Vec3(-width+.68,i==0?ShipDeck.floor(4):ShipDeck.HOLD_FLOOR,6.85));
            level.getChunkSource().move(player);
        }
        var done=new java.util.concurrent.atomic.AtomicBoolean();
        Runnable cleanup=()->{
            if(!done.compareAndSet(false,true))return;
            upper.close();lower.close();ship.discard();
        };
        for(int tick=1;tick<=240;tick++){
            int frame=tick;
            test.runAtTickTime(frame,()->{
                if(done.get())return;
                try{
                    // Exercise the real packet handler against pressure beyond the face. Mark the
                    // grounded state false to isolate wall contacts from automatic rail step-up.
                    for(var member:crew){
                        var player=member.player;
                        var pose=ship.deckPose();
                        var before=pose.local(player.position());
                        double along=frame<60?0:frame/20%2==0?.005:-.005;
                        var wanted=pose.world(before.add(-.056,0,along));
                        player.setOnGround(false);
                        player.connection.resetPosition();
                        int corrections=member.positionCorrections;
                        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
                            wanted.x,wanted.y,wanted.z,false));
                        var actual=pose.local(player.position());
                        test.assertTrue(corrections==member.positionCorrections,"Wall caused a network position correction at "+frame
                            +" on "+player.getScoreboardName()+" at "+before+" wanted "+pose.local(wanted)+" actual "+actual);
                        test.assertTrue(actual.x< -width+.68 && actual.x> -width+.44,"Penetrated wall or moved away at "+frame
                            +" on "+player.getScoreboardName()+" before="+before+" wanted="+pose.local(wanted)+" actual="+actual
                            +" shipAlive="+ship.isAlive()+" shipBox="+ship.getBoundingBoxForCulling()+" playerBox="+player.getBoundingBox()
                            +" shipsFound="+level.getEntitiesOfClass(FishingShip.class,ShipCollision.search(player.getBoundingBox(),9),e->true).size());
                        if(frame>10)test.assertTrue(Math.abs(actual.z-before.z-along)<1e-5 && Math.abs(actual.x-before.x)<1e-5,
                            "Wall pressure produced drift or stick-slip at "+frame+" from "+before+" to "+actual);
                    }
                    if(frame==240){cleanup.run();test.succeed();}
                }catch(RuntimeException | Error failed){cleanup.run();throw failed;}
            });
        }
    }

    private static void exerciseWorkbench(GameTestHelper test,ServerPlayer player,FishingShip ship) {
        var station=ShipDeck.Station.WORKBENCH;
        var p=ShipDeck.plan(ship.tier()).stations().get(station.ordinal()).getCenter();
        reposition(player,ship,ship.tier()>=3?lowerApproach(p):new Vec3(p.x*.41,ShipDeck.floor(ship.tier())+.025,p.z));
        interact(test,player,ship,station);
        test.assertTrue(player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu,
            "Visible workbench did not open the vanilla 3x3 grid");
        var menu=player.containerMenu;
        long sticks=player.getInventory().countItem(Items.STICK);
        menu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS));
        menu.getSlot(4).set(new ItemStack(Items.OAK_PLANKS));
        test.assertTrue(menu.getSlot(0).getItem().is(Items.STICK),"Server recipe did not match");
        menu.quickMoveStack(player,0);
        test.assertTrue(player.getInventory().countItem(Items.STICK)==sticks+4
            && menu.getSlot(1).getItem().isEmpty() && menu.getSlot(4).getItem().isEmpty(),
            "Quick move lost or duplicated crafting ingredients or result");
        long returned=player.getInventory().countItem(Items.EMERALD);
        menu.getSlot(2).set(new ItemStack(Items.EMERALD));
        player.closeContainer();
        test.assertTrue(player.getInventory().countItem(Items.EMERALD)==returned+1,"Remaining ingredient was not returned exactly once");
    }

    private static void checkDeckTransport(GameTestHelper test,ServerPlayer player,FishingShip ship){
        var level=player.serverLevel();
        var start=ship.position();
        float angle=ship.getYRot();
        var points=java.util.List.of(new Vec3(-.75,ShipDeck.floor(ship.tier()),2.7),new Vec3(0,ShipDeck.HOLD_FLOOR,9.2));
        var items=new java.util.ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        try(var upper=new RestPlayer(level,"upper-deck-transport")){
            for(var point:points){
                var at=ship.deckPose().world(point.add(-.30,.005,0));
                var drop=new net.minecraft.world.entity.item.ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.STICK));
                drop.setDeltaMovement(Vec3.ZERO);
                level.addFreshEntity(drop);
                items.add(drop);
            }
            reposition(upper.player,ship,points.get(0).add(.35,.025,0));
            reposition(player,ship,points.get(1).add(.35,.025,0));
            ship.tick();
            var playerLocal=ship.deckPose().local(player.position());
            var upperLocal=ship.deckPose().local(upper.player.position());
            ship.setPos(ship.position().add(.27,0,-.18));
            ship.setYRot(ship.getYRot()+7.5f);
            ship.tick();
            test.assertTrue(ship.deckPose().local(player.position()).distanceToSqr(playerLocal)<.025,
                "Standing player slipped off the lower deck during a turn");
            test.assertTrue(ship.deckPose().local(upper.player.position()).distanceToSqr(upperLocal)<.025,
                "Standing player slipped off the main deck during a turn");
            for(int i=0;i<items.size();i++){
                var actual=ship.deckPose().local(items.get(i).position());
                test.assertTrue(actual.distanceToSqr(points.get(i).add(-.30,0,0))<.025,"Dropped item slipped on deck "+i);
            }
            upper.player.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,.38,0));
            var jump=ship.deckPose().local(upper.player.position());
            test.assertTrue(jump.y>points.get(0).y+.3,"Open upper deck did not allow a jump");
            ship.setPos(ship.position().add(.19,0,-.12));
            ship.setYRot(ship.getYRot()-5f);
            ship.tick();
            var carriedJump=ship.deckPose().local(upper.player.position());
            test.assertTrue(carriedJump.distanceToSqr(jump)<.018,"Jump displaced the player relative to the moving deck");
        }finally{
            items.forEach(Entity::discard);
            ship.setYRot(angle);
            ship.setPos(start);
            ship.setOldPosAndRot();
        }
    }

    private static void exerciseFlagshipPacking(GameTestHelper test,ServerPlayer owner,FishingShip ship,ShipKit kit,
                                                BlockPos surface,Vec3 land, float yaw){
        var level=owner.serverLevel();
        var plan=ShipDeck.plan(4);
        owner.getInventory().setItem(owner.getInventory().selected,ItemStack.EMPTY);
        ship.setCustomName(net.minecraft.network.chat.Component.literal("Floating Fortress"));
        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
        ship.hold.setItem(FishingShip.RIG+1,new ItemStack(Ships.Rig.CHARM.item.get()));
        ship.hold.setItem(FishingShip.SOCKET,new ItemStack(RiverCraft.TROPHY_WATER.get()));
        ship.hold.setItem(FishingShip.RIG+2,new ItemStack(Ships.Rig.WELL.item.get()));
        ship.hold.setItem(FishingShip.WELL,new ItemStack(ForgottenOcean.LUNAR_CARP.get()));
        ship.hold.setItem(FishingShip.artSlot(15),new ItemStack(RiverCraft.portraitAt(15)));
        ship.galley.setItem(0,new ItemStack(Items.COD,3));
        ship.log.repairs=5;
        ship.toggleAnchor();
        ship.prepareLaunch(ship.getX(),ship.getY()+ShipDeck.WATERLINE,ship.getZ());
        var rack=plan.furniture(ShipDeck.Station.RACK).getCenter();
        var rackApproach=new Vec3(rack.x*.38,ShipDeck.floor(4)+.025,rack.z);
        try(var crew=new RestPlayer(level,"fortress-crew")){
            reposition(owner,ship,new Vec3(0,ShipDeck.HOLD_FLOOR+.025,plan.berth(0).getCenter().z));
            test.assertTrue(ship.beginRest(owner,0),"Flagship berth could not be used before packing");
            test.assertTrue("pack_berth".equals(ShipPacking.problem(owner,ship)),"Occupied berth was not reported");
            owner.stopRiding();
            reposition(owner,ship,rackApproach);
            reposition(crew.player,ship,new Vec3(0,ShipDeck.HOLD_FLOOR+.025,5.3));
            test.assertTrue("pack_owner".equals(ShipPacking.problem(crew.player,ship)),"Non-owner can pack");
            test.assertTrue("pack_deck".equals(ShipPacking.problem(owner,ship)),"Lower deck crew was ignored");
            reposition(crew.player,ship,new Vec3(40,0,0));
            reposition(owner,ship,new Vec3(17,ShipDeck.floor(4),17));
            test.assertTrue("pack_reach".equals(ShipPacking.problem(owner,ship)),"Diagonal AABB accepted a remote position");
            reposition(owner,ship,rackApproach);
        }
        var before=new CompoundTag();
        ship.addAdditionalSaveData(before);
        interact(test,owner,ship,ShipDeck.Station.RACK);
        var rackMenu=(ShipMenu)owner.containerMenu;
        test.assertTrue(rackMenu.stillValid(owner) && rackMenu.clickMenuButton(owner,4) && ship.isRemoved(),
            "Owner on the aft deck could not pack through the rack");
        var stack=owner.getInventory().items.stream().filter(ShipKit::packed).findFirst().orElseThrow();
        UUID key=stack.getTag().getUUID(ShipPacking.KEY);
        owner.getInventory().removeItem(stack);
        owner.getInventory().setItem(owner.getInventory().selected,stack);
        owner.setPos(land);
        kit.launchClick(owner,stack,surface,surface.getX()+.5,surface.getZ()+.5,yaw);
        var returned=level.getEntitiesOfClass(FishingShip.class,new AABB(surface).inflate(44),s->s.isOwnedBy(owner));
        test.assertTrue(stack.isEmpty() && returned.size()==1 && ShipPacking.get(owner).take(key)==null,
            "Flagship could not be redeployed exactly once");
        var restored=returned.get(0);
        try{
            var after=new CompoundTag();
            restored.addAdditionalSaveData(after);
            for(String field:java.util.List.of("ShipId","Tier","Captain","Hull","Sail","CustomSail","Anchored",
                                               "Items","Voyage","Flag","Chart","Galley","AutoWell"))
                test.assertTrue(java.util.Objects.equals(before.get(field),after.get(field)),"Packing changed "+field);
            test.assertTrue(ship.getCustomName().equals(restored.getCustomName()),"Packing changed the custom name");
            reposition(owner,restored,new Vec3(0,ShipDeck.HOLD_FLOOR+.025,plan.berth(0).getCenter().z));
            owner.setShiftKeyDown(true);
            try{
                interact(test,owner,restored,ShipDeck.Station.BED);
                test.assertTrue(owner.containerMenu instanceof ShipMenu menu && menu.stillValid(owner)
                    && menu.clickMenuButton(owner,4) && restored.isRemoved(),"Owner could not pack from the ship management menu");
            }finally{owner.setShiftKeyDown(false);}
        }finally{restored.discard();}
    }

    private static void exerciseCabinStation(GameTestHelper test,ServerPlayer player,FishingShip ship,ShipDeck.Station station) {
        var plan = ShipDeck.plan(ship.tier());
        var center = plan.stations().get(station.ordinal()).getCenter();
        double x = Math.abs(center.x) < .85 ? center.x : center.x*.38;
        double z = station == ShipDeck.Station.CHART && ship.tier()>=3 || station==ShipDeck.Station.JOURNAL
            ? center.z+.72 : center.z;
        reposition(player,ship,center.y<ShipDeck.floor(ship.tier())?lowerApproach(center)
            :new Vec3(x,ShipDeck.floor(ship.tier())+.025,z));
        interact(test,player,ship,station);
        test.assertTrue(player.containerMenu instanceof ShipCabinMenu menu && menu.ship==ship && menu.page==station.page(),
            "Station did not open "+station+" at "+ship.getYRot());
        player.closeContainer();
    }

    private static Vec3 lowerApproach(Vec3 station){
        return new Vec3(Math.copySign(.65,station.x),ShipDeck.HOLD_FLOOR+.025,station.z);
    }

    private static void reposition(ServerPlayer p,FishingShip ship,Vec3 local){
        p.setPos(ship.deckPose().world(local));
        p.setOldPosAndRot();
    }

    private static void interact(GameTestHelper test,ServerPlayer p,FishingShip ship,ShipDeck.Station station){
        interactAt(test,p,ship,station,ShipDeck.plan(ship.tier()).stations().get(station.ordinal()).getCenter());
    }

    private static void interactAt(GameTestHelper test,ServerPlayer p,FishingShip ship,ShipDeck.Station station,Vec3 target){
        var plan=ShipDeck.plan(ship.tier());
        var eye=ship.deckPose().local(p.getEyePosition());
        var selected=ShipStations.pick(plan,ship.tier(),eye,target);
        test.assertTrue(selected!=null && selected.station()==station,"Station ray "+station);
        ShipStations.handle(p,ship.getId(),station.ordinal(),selected.point());
    }

    @GameTest(template="tidal_pool",timeoutTicks=200)
    public static void shipRespawn(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(5200,0,5200).atY(144);
        for(int cx=-4;cx<=4;cx++)for(int cz=-4;cz<=4;cz++)level.getChunkAt(origin.offset(cx*16,0,cz*16));
        for(var cell:BlockPos.betweenClosed(origin.offset(-18,-1,-18),origin.offset(48,0,35)))
            level.setBlock(cell,ForgottenOcean.SEA.get().defaultBlockState(),2);
        var a=new RestPlayer(level,"respawn-a");
        var b=new RestPlayer(level,"respawn-b");
        a.player.setPos(origin.getX()+.5,origin.getY()+2.0,origin.getZ()-4.0);
        b.player.setPos(origin.getX()+.5,origin.getY()+2.0,origin.getZ()-4.0);
        level.getChunkSource().move(a.player);
        level.getChunkSource().move(b.player);
        FishingShip ship=Ships.TYPE.get().create(level);
        FishingShip clone=null;
        try{
            while(ship.tier()<3)ship.upgrade();
            ship.owner=a.player.getUUID();
            ship.setCustomName(net.minecraft.network.chat.Component.literal("Dawnbreaker"));
            ship.prepareLaunch(origin.getX()+.5,origin.getY()+.88,origin.getZ()+.5);
            level.addFreshEntity(ship);
            ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
            ship.toggleAnchor();

            // 1. Bind respawn via bed rest
            var bed=ShipDeck.plan(3).furniture(ShipDeck.Station.BED);
            reposition(a.player,ship,new Vec3(-.52,ShipDeck.HOLD_FLOOR+.025,bed.getCenter().z));
            test.assertTrue(ship.beginRest(a.player),"Rest failed");
            var binding=ShipRespawn.get(level.getServer()).get(a.player.getUUID());
            test.assertTrue(binding!=null && binding.shipId().equals(ship.shipId()),"Ship respawn binding missing");
            test.assertTrue(ShipRespawn.get(level.getServer()).get(b.player.getUUID())==null,"Multiplayer leaked binding to player B");
            a.player.stopRiding();

            // 2. Move ship 30 blocks away and respawn player A -> lands on moved ship!
            ship.toggleAnchor();
            ship.prepareLaunch(origin.getX()+30.5,origin.getY()+.88,origin.getZ()+.5);
            a.player.setPos(origin.getX()-5.0,origin.getY()+2.0,origin.getZ()-5.0);
            test.assertTrue(ShipRespawn.applyRespawn(a.player),"Respawn on moved ship failed");
            test.assertTrue(Math.abs(a.player.getX()-(origin.getX()+30.5))<3.0,"Respawn used stale coordinates instead of moved ship");

            // 3. Pack ship -> fallback respawn (returns false); re-deploy -> preserves ShipId and works again!
            UUID stableId=ship.shipId();
            ship.toggleAnchor();
            reposition(a.player,ship,new Vec3(0,ShipDeck.HOLD_FLOOR+.025,0));
            test.assertTrue(ShipPacking.pack(a.player,ship),"Pack failed");
            test.assertTrue(!ShipRespawn.applyRespawn(a.player),"Packed ship should fall back to backup respawn");
            var packedStack=ItemStack.EMPTY;
            for(int i=0;i<a.player.getInventory().getContainerSize();i++){
                var s=a.player.getInventory().getItem(i);
                if(ShipKit.packed(s)){packedStack=s;break;}
            }
            test.assertTrue(!packedStack.isEmpty(),"Packed kit missing");
            var kit=(ShipKit)packedStack.getItem();
            var surface=origin.offset(30,0,1);
            a.player.setPos(surface.getX()+.5,origin.getY()+1.05,surface.getZ()-2.5);
            kit.launchClick(a.player,packedStack,surface,surface.getX()+.5,surface.getZ()+.5,0f);
            var redeployed=level.getEntitiesOfClass(FishingShip.class,new AABB(surface).inflate(16),s->s.isOwnedBy(a.player));
            test.assertTrue(redeployed.size()==1,"Re-deploy failed");
            ship=redeployed.get(0);
            test.assertTrue(stableId.equals(ship.shipId()),"ShipId changed across pack/unpack");
            test.assertTrue(ShipRespawn.applyRespawn(a.player),"Respawn failed after re-deploying ship");

            // 4. Duplicate ShipId protection
            clone=Ships.TYPE.get().create(level);
            while(clone.tier()<3)clone.upgrade();
            var tag=new CompoundTag();
            ship.addAdditionalSaveData(tag);
            clone.readAdditionalSaveData(tag);
            ShipRespawn.ensureUniqueId(clone);
            test.assertTrue(!clone.shipId().equals(ship.shipId()),"Duplicate ShipId was not regenerated");

            // 5. Regular bed replaces ship respawn binding
            ShipRespawn.onSetSpawn(new net.minecraftforge.event.entity.player.PlayerSetSpawnEvent(
                a.player,net.minecraft.world.level.Level.OVERWORLD,new BlockPos(10,64,10),false));
            test.assertTrue(ShipRespawn.get(level.getServer()).get(a.player.getUUID())==null,"Regular bed did not clear ship respawn");

            // 6. Destroyed ship falls back safely
            test.assertTrue(ShipRespawn.bind(a.player,ship),"Re-bind failed");
            ship.discard();
            test.assertTrue(!ShipRespawn.applyRespawn(a.player),"Destroyed ship should fall back safely");
        }finally{
            if(ship!=null)ship.discard();
            if(clone!=null)clone.discard();
            ShipRespawn.clear(a.player);
            ShipRespawn.clear(b.player);
            a.close();b.close();
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool")
    public static void oceanHeartCreative(GameTestHelper test){
        var tab=RiverCraft.TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(FeatureFlags.DEFAULT_FLAGS,true,test.getLevel().registryAccess()));
        test.assertTrue(tab.getDisplayItems().stream().anyMatch(s->s.is(ForgottenOcean.HEART.get())),"Heart absent from RiverCraft tab");
        test.assertTrue(tab.getSearchTabDisplayItems().stream().anyMatch(s->s.is(ForgottenOcean.HEART.get())),"Heart absent from creative search");
        test.succeed();
    }

    @GameTest(template="tidal_pool",timeoutTicks=400)
    public static void shipPhysicsStabilizationAllTiers(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(5600,0,5648).atY(147);
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)level.getChunkAt(origin.offset(cx*16,0,cz*16));
        for(var cell:BlockPos.betweenClosed(origin.offset(-10,-1,-10),origin.offset(10,0,10)))
            level.setBlock(cell,ForgottenOcean.SEA.get().defaultBlockState(),2);
        float[] headings={19.35f,37.42f,127.68f,213.19f};
        try(var crew=new RestPlayer(level,"stabilization-probe")){
            var player=crew.player;
            for(int tier=1;tier<=4;tier++){
                var ship=Ships.TYPE.get().create(level);
                while(ship.tier()<tier)ship.upgrade();
                float yaw=headings[tier-1];
                ship.setYRot(yaw);
                ship.prepareLaunch(origin.getX()+.5,origin.getY()+.88,origin.getZ()+.5);
                if(tier>=2){
                    ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
                    ship.toggleAnchor();
                }
                test.assertTrue(level.addFreshEntity(ship),"Could not spawn ship tier "+tier);
                try{
                    // 1. Exact float yaw synchronization check (no 8-bit 1.40625 deg quantization).
                    float syncedYaw=ship.getEntityData().get(FishingShip.SYNC_YAW);
                    test.assertTrue(Math.abs(syncedYaw-yaw)<1e-5f,
                        "SYNC_YAW drifted at tier "+tier+" expected "+yaw+" got "+syncedYaw);

                    var plan=ShipDeck.plan(tier);
                    double deck=ShipDeck.floor(tier);
                    double width=plan.halfWidth();
                    int side=tier==2?1:-1;
                    double zStart=tier>=3?4.8:1.2;
                    double zMax=tier==4?8.5:(tier==3?6.5:1.65);
                    double zMin=tier>=3?4.6:1.10;

                    // 2. Grounded 240-tick upper-deck bulwark & gunport slide with real packet handler (onGround=true!).
                    reposition(player,ship,tier==1?new Vec3(0,deck,-plan.halfLength()+.70):new Vec3(side*(width-.70),deck,zStart));
                    level.getChunkSource().move(player);
                    player.setOnGround(true);
                    player.connection.resetPosition();
                    double dir=1;
                    for(int tick=0;tick<240;tick++){
                        var pose=ship.deckPose();
                        var before=pose.local(player.position());
                        Vec3 localAsk;
                        if(tier==1){
                            if(before.x>=0.15)dir=-1;
                            if(before.x<=-0.15)dir=1;
                            localAsk=new Vec3(dir*.015,-0.0784,-.065);
                        }else{
                            if(before.z>=zMax)dir=-1;
                            if(before.z<=zMin)dir=1;
                            localAsk=new Vec3(side*.065,-0.0784,dir*.04);
                        }
                        var req=pose.world(localAsk).subtract(pose.origin());
                        var clientMoved=ShipMotion.collide(player,req);
                        test.assertTrue(clientMoved!=null,"Client sweep returned null on tier "+tier);
                        var target=player.position().add(clientMoved);
                        int prevCorrections=crew.positionCorrections;
                        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
                            target.x,target.y,target.z,true));
                        var actual=pose.local(player.position());
                        test.assertTrue(crew.positionCorrections==prevCorrections,
                            "Server correction during grounded bulwark slide T"+tier+" tick="+tick+" before="+before+" actual="+actual);
                        // Tier 1 stern sits adjacent to the 0.46-high captain seat; bulwark climb (0.89+) must never occur.
                        double maxAllowedY=tier==1?deck+0.47:deck+0.01;
                        test.assertTrue(actual.y>=deck-0.01 && actual.y<=maxAllowedY,
                            "Unexpected vertical hop on bulwark T"+tier+" tick="+tick+" y="+actual.y+" deck="+deck
                            +" before="+before+" clientMoved="+clientMoved);
                        if(tier==1)test.assertTrue(actual.z>-plan.halfLength()+.40,"Skiff stern penetration tick="+tick+" z="+actual.z);
                        else test.assertTrue(side*actual.x<width-.44,"Bulwark penetration T"+tier+" tick="+tick+" x="+actual.x);
                        test.assertTrue(player.onGround(),"Lost onGround during grounded bulwark slide T"+tier+" tick="+tick);
                    }

                    // 3. Lower-deck corner 240-tick grounded test (Tiers 3 & 4).
                    if(tier>=3){
                        double cornerZ=tier==4?-13.8:-10.4;
                        reposition(player,ship,new Vec3(0.45,ShipDeck.HOLD_FLOOR,cornerZ));
                        player.setOnGround(true);
                        player.connection.resetPosition();
                        for(int tick=0;tick<240;tick++){
                            var pose=ship.deckPose();
                            var before=pose.local(player.position());
                            var req=pose.world(new Vec3(.07,-0.0784,-.05)).subtract(pose.origin());
                            var clientMoved=ShipMotion.collide(player,req);
                            test.assertTrue(clientMoved!=null,"Lower deck sweep returned null T"+tier);
                            var target=player.position().add(clientMoved);
                            int prevCorrections=crew.positionCorrections;
                            player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
                                target.x,target.y,target.z,true));
                            var actual=pose.local(player.position());
                            test.assertTrue(crew.positionCorrections==prevCorrections,
                                "Server correction in lower corner T"+tier+" tick="+tick+" before="+before+" actual="+actual);
                            test.assertTrue(Math.abs(actual.y-ShipDeck.HOLD_FLOOR)<0.01,
                                "Vertical jump in lower corner T"+tier+" tick="+tick+" y="+actual.y);
                            test.assertTrue(player.onGround(),"Lost onGround in lower corner T"+tier+" tick="+tick);
                        }
                    }

                    // 4. Moving & turning unanchored ship with simultaneous deck carry + wall slide (60 ticks).
                    if(ship.anchored())ship.toggleAnchor();
                    reposition(player,ship,tier==1?new Vec3(0,deck,-plan.halfLength()+.70):new Vec3(side*(width-.70),deck,zStart));
                    player.setOnGround(true);
                    player.connection.resetPosition();
                    ship.tick();
                    for(int tick=0;tick<60;tick++){
                        ship.setPos(ship.getX()+.04,ship.getY(),ship.getZ()+.025);
                        ship.setYRot(ship.getYRot()+0.35f);
                        ship.tick();
                        var pose=ship.deckPose();
                        var localMove=tier==1?new Vec3(.01,-0.0784,-.05):new Vec3(side*.05,-0.0784,.02);
                        var req=pose.world(localMove).subtract(pose.origin());
                        var clientMoved=ShipMotion.collide(player,req);
                        test.assertTrue(clientMoved!=null,"Moving ship sweep returned null T"+tier);
                        var target=player.position().add(clientMoved);
                        int prevCorrections=crew.positionCorrections;
                        player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(
                            target.x,target.y,target.z,true));
                        var actual=pose.local(player.position());
                        test.assertTrue(crew.positionCorrections==prevCorrections,
                            "Server correction while moving+turning T"+tier+" tick="+tick);
                        double maxMoveY=tier==1?deck+0.48:deck+0.02;
                        test.assertTrue(actual.y>=deck-0.02 && actual.y<=maxMoveY,
                            "Vertical drift while moving+turning T"+tier+" tick="+tick+" y="+actual.y);
                    }
                }finally{ship.discard();}
            }
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool",timeoutTicks=160)
    public static void shipDroppedItemStabilityAllTiers(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin=test.absolutePos(new BlockPos(1,2,1)).offset(6200,0,6248).atY(147);
        for(int cx=-1;cx<=1;cx++)for(int cz=-1;cz<=1;cz++)level.getChunkAt(origin.offset(cx*16,0,cz*16));
        for(var cell:BlockPos.betweenClosed(origin.offset(-10,-1,-10),origin.offset(10,0,10)))
            level.setBlock(cell,ForgottenOcean.SEA.get().defaultBlockState(),2);
        float[] headings={23f,53f,37f,127f};
        try(var observer=new RestPlayer(level,"item-observer")){
            observer.player.teleportTo(level,origin.getX()+.5,origin.getY()+14,origin.getZ()+.5,0,0);
            level.getChunkSource().move(observer.player);
            for(int tier=1;tier<=4;tier++){
                var ship=Ships.TYPE.get().create(level);
                while(ship.tier()<tier)ship.upgrade();
                ship.setYRot(headings[tier-1]);
                ship.prepareLaunch(origin.getX()+.5,origin.getY()+.88,origin.getZ()+.5);
                if(tier>=2){
                    ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.ANCHOR.item.get()));
                    ship.toggleAnchor();
                }
                test.assertTrue(level.addFreshEntity(ship),"Could not spawn ship tier "+tier+" for item test");
                var plan=ShipDeck.plan(tier);
                double deck=ShipDeck.floor(tier);
                var spawned=new java.util.ArrayList<net.minecraft.world.entity.item.ItemEntity>();
                try{
                    // 1. Upper-deck drop (and lower-deck drop on T3-T4) plus micro-dip quantization recovery check.
                    var upperLocalStart=new Vec3(0,deck+.65,tier==1?.25:2.20);
                    var upperPos=ship.deckPose().world(upperLocalStart);
                    var upperItem=new net.minecraft.world.entity.item.ItemEntity(level,upperPos.x,upperPos.y,upperPos.z,new ItemStack(Items.COD));
                    upperItem.setDeltaMovement(Vec3.ZERO);
                    level.addFreshEntity(upperItem);
                    spawned.add(upperItem);

                    // Micro-dipped item simulating 1/4096 packet quantization just below upper deck surface.
                    var dipPos=ship.deckPose().world(new Vec3(tier==1?-.45:-.80,deck-.003,tier==1?.20:2.40));
                    var dipItem=new net.minecraft.world.entity.item.ItemEntity(level,dipPos.x,dipPos.y,dipPos.z,new ItemStack(Items.SALMON));
                    dipItem.setDeltaMovement(Vec3.ZERO);
                    level.addFreshEntity(dipItem);
                    spawned.add(dipItem);

                    net.minecraft.world.entity.item.ItemEntity lowerItem=null;
                    net.minecraft.world.entity.item.ItemEntity hatchItem=null;
                    if(tier>=3){
                        var lowerPos=ship.deckPose().world(new Vec3(0,ShipDeck.HOLD_FLOOR+.65,4.20));
                        lowerItem=new net.minecraft.world.entity.item.ItemEntity(level,lowerPos.x,lowerPos.y,lowerPos.z,new ItemStack(Items.STICK));
                        lowerItem.setDeltaMovement(Vec3.ZERO);
                        level.addFreshEntity(lowerItem);
                        spawned.add(lowerItem);

                        // Item dropped directly over the open central hatch must fall cleanly into the hold.
                        var hatchPos=ship.deckPose().world(new Vec3(0,deck+.45,(ShipDeck.HATCH_AFT+ShipDeck.HATCH_FORE)*.5));
                        hatchItem=new net.minecraft.world.entity.item.ItemEntity(level,hatchPos.x,hatchPos.y,hatchPos.z,new ItemStack(Items.IRON_INGOT));
                        hatchItem.setDeltaMovement(Vec3.ZERO);
                        level.addFreshEntity(hatchItem);
                        spawned.add(hatchItem);
                    }

                    // Overboard item dropped outside the rail must fall naturally into the water below.
                    var overPos=ship.deckPose().world(new Vec3(plan.halfWidth()+.55,deck+.50,0));
                    var overItem=new net.minecraft.world.entity.item.ItemEntity(level,overPos.x,overPos.y,overPos.z,new ItemStack(Items.STRING));
                    overItem.setDeltaMovement(Vec3.ZERO);
                    level.addFreshEntity(overItem);
                    spawned.add(overItem);

                    // Let items fall and settle (35 ticks), incrementing tickCount as ServerLevel.tickNonPassenger does.
                    for(int t=0;t<35;t++){
                        ship.tick();
                        for(var item:spawned)if(item.isAlive()){item.tickCount++;item.tick();}
                    }
                    test.assertTrue(ship.deckPose().local(overItem.position()).y<deck-.35,
                        "Overboard item failed to fall naturally off tier "+tier+" y="+ship.deckPose().local(overItem.position()).y);
                    overItem.discard();

                    for(int t=0;t<120;t++){
                        ship.tick();
                        for(var item:spawned)if(item.isAlive()){item.tickCount++;item.tick();}
                        var ul=ship.deckPose().local(upperItem.position());
                        double uvy=upperItem.getDeltaMovement().y;
                        test.assertTrue(Math.abs(ul.y-deck)<.006 && upperItem.onGround()
                            && uvy<=1e-5 && uvy>=-0.17
                            && Math.abs(upperItem.getY()-upperItem.yo)<.006,
                            "Upper-deck item bounced or drifted T"+tier+" tick="+t+" local="+ul
                            +" vy="+uvy+" onGround="+upperItem.onGround()
                            +" dyOld="+(upperItem.getY()-upperItem.yo));
                        var dl=ship.deckPose().local(dipItem.position());
                        test.assertTrue(Math.abs(dl.y-deck)<.006 && dipItem.onGround()
                            && dipItem.getDeltaMovement().y<=1e-5 && Math.abs(dipItem.getY()-dipItem.yo)<.006,
                            "Micro-dipped upper-deck item bounced or drifted T"+tier+" tick="+t+" local="+dl
                            +" vy="+dipItem.getDeltaMovement().y);
                        if(lowerItem!=null){
                            var ll=ship.deckPose().local(lowerItem.position());
                            double lvy=lowerItem.getDeltaMovement().y;
                            test.assertTrue(Math.abs(ll.y-ShipDeck.HOLD_FLOOR)<.006 && lowerItem.onGround()
                                && lvy<=1e-5 && lvy>=-0.17 && Math.abs(lowerItem.getY()-lowerItem.yo)<.006,
                                "Lower-deck item bounced T"+tier+" tick="+t+" local="+ll+" vy="+lvy);
                        }
                        if(hatchItem!=null){
                            var hl=ship.deckPose().local(hatchItem.position());
                            test.assertTrue(Math.abs(hl.y-ShipDeck.HOLD_FLOOR)<.006 && hatchItem.onGround(),
                                "Hatch-dropped item did not land on lower deck T"+tier+" tick="+t+" local="+hl);
                        }
                    }

                    // 2. Unanchored moving + turning ship for 60 ticks: items must ride along without bouncing or slipping.
                    if(ship.anchored())ship.toggleAnchor();
                    var upperRef=ship.deckPose().local(upperItem.position());
                    var lowerRef=lowerItem==null?null:ship.deckPose().local(lowerItem.position());
                    for(int t=0;t<60;t++){
                        ship.setPos(ship.getX()+.04,ship.getY(),ship.getZ()+.025);
                        ship.setYRot(ship.getYRot()+.40f);
                        ship.tick();
                        for(var item:spawned)if(item.isAlive()){item.tickCount++;item.tick();}
                        var ul=ship.deckPose().local(upperItem.position());
                        test.assertTrue(ul.distanceTo(upperRef)<.035 && Math.abs(ul.y-deck)<.01
                            && upperItem.getDeltaMovement().y<=1e-5,
                            "Upper-deck item slipped/bounced on moving+turning T"+tier+" tick="+t+" ref="+upperRef+" now="+ul
                            +" vy="+upperItem.getDeltaMovement().y);
                        if(lowerItem!=null){
                            var ll=ship.deckPose().local(lowerItem.position());
                            test.assertTrue(ll.distanceTo(lowerRef)<.035 && Math.abs(ll.y-ShipDeck.HOLD_FLOOR)<.01
                                && lowerItem.getDeltaMovement().y<=1e-5,
                                "Lower-deck item slipped/bounced on moving+turning T"+tier+" tick="+t+" ref="+lowerRef+" now="+ll
                                +" vy="+lowerItem.getDeltaMovement().y);
                        }
                    }
                }finally{
                    spawned.forEach(Entity::discard);
                    ship.discard();
                }
            }
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=120)
    public static void shipCaptainCabinetPersistence(GameTestHelper test) {
        var level = test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin = test.absolutePos(new BlockPos(1, 2, 1)).offset(6340, 0, 6248).atY(147);
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.getChunkAt(origin.offset(cx * 16, 0, cz * 16));
        for (var cell : BlockPos.betweenClosed(origin.offset(-10, -1, -10), origin.offset(10, 0, 10)))
            level.setBlock(cell, ForgottenOcean.SEA.get().defaultBlockState(), 2);
        try (var owner = new RestPlayer(level, "cab-owner"); var guest = new RestPlayer(level, "cab-guest")) {
            var ship = Ships.TYPE.get().create(level);
            ship.upgrade(); // Tier 2 Cutter
            ship.owner = owner.player.getUUID();
            ship.prepareLaunch(origin.getX() + .5, origin.getY() + .88, origin.getZ() + .5);
            test.assertTrue(level.addFreshEntity(ship), "Could not spawn Cutter for cabinet test");
            try {
                owner.player.teleportTo(level, origin.getX() + .5, origin.getY() + ShipDeck.floor(2) + .1, origin.getZ() + .5, 0, 0);
                guest.player.teleportTo(level, origin.getX() + .5, origin.getY() + ShipDeck.floor(2) + .1, origin.getZ() + .5, 0, 0);
                // Access permissions enforced: owner yes, guest no.
                test.assertTrue(ShipCabinMenu.access(owner.player, ship, ShipCabinMenu.Page.CABINET), "Owner denied Captain's Cabinet");
                test.assertTrue(!ShipCabinMenu.access(guest.player, ship, ShipCabinMenu.Page.CABINET), "Guest allowed into Captain's Cabinet");
                // Open menu: verify 9 cabinet slots + door-open state + main cargo hold unchanged.
                var menu = new ShipCabinMenu(1, owner.player.getInventory(), ship, ShipCabinMenu.Page.CABINET, java.util.List.of());
                test.assertTrue(ship.getEntityData().get(FishingShip.CABINET_OPEN), "Cabinet door did not open");
                test.assertTrue(ship.cargo() == 27, "Main Cutter cargo hold capacity changed: " + ship.cargo());
                ship.cabinet.setItem(0, new ItemStack(Items.COMPASS));
                ship.cabinet.setItem(8, new ItemStack(Items.SPYGLASS));
                menu.removed(owner.player);
                test.assertTrue(!ship.getEntityData().get(FishingShip.CABINET_OPEN), "Cabinet door did not close");
                // Upgrade preserves cabinet contents and keeps main hold 54.
                ship.upgrade(); // Tier 3 Wanderer
                test.assertTrue(ship.cargo() == 54, "Main Wanderer cargo hold capacity changed: " + ship.cargo());
                test.assertTrue(ship.cabinet.getItem(0).is(Items.COMPASS) && ship.cabinet.getItem(8).is(Items.SPYGLASS),
                    "Cabinet items lost on ship upgrade");
                // Pack & restore via NBT snapshot preserves cabinet contents cleanly!
                var saved = new net.minecraft.nbt.CompoundTag();
                ship.addAdditionalSaveData(saved);
                var restored = Ships.TYPE.get().create(level);
                restored.readAdditionalSaveData(saved);
                test.assertTrue(restored.cabinet.getItem(0).is(Items.COMPASS) && restored.cabinet.getItem(8).is(Items.SPYGLASS),
                    "Cabinet items lost after pack/redeploy save-load cycle");
            } finally {
                ship.discard();
            }
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=120)
    public static void shipMessTableSeatingAndMotion(GameTestHelper test) {
        var level = test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var origin = test.absolutePos(new BlockPos(1, 2, 1)).offset(6440, 0, 6248).atY(147);
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.getChunkAt(origin.offset(cx * 16, 0, cz * 16));
        for (var cell : BlockPos.betweenClosed(origin.offset(-10, -1, -10), origin.offset(10, 0, 10)))
            level.setBlock(cell, ForgottenOcean.SEA.get().defaultBlockState(), 2);
        try (var captain = new RestPlayer(level, "mess-cap"); var diner = new RestPlayer(level, "mess-diner")) {
            CampaignWorldData.Team team = CampaignWorldData.get(level.getServer()).ensureTeam(captain.player);
            team.rights = 4; team.victoryCommitted = true;
            for (int tier : new int[]{3, 4}) {
                var ship = Ships.TYPE.get().create(level);
                while (ship.tier() < tier) ship.upgrade();
                ship.owner = captain.player.getUUID();
                ship.prepareLaunch(origin.getX() + .5, origin.getY() + .88, origin.getZ() + .5);
                test.assertTrue(level.addFreshEntity(ship), "Could not spawn tier " + tier + " for mess seat test");
                try {
                    var plan = ShipDeck.plan(tier);
                    test.assertTrue(plan.interior().messSeats().size() == (tier == 3 ? 2 : 4), "Wrong mess seat count on T" + tier);
                    // Stand diner on lower deck aisle and sit at MESS_SEAT_1
                    var aisle = ship.deckPose().world(new Vec3(0, ShipDeck.HOLD_FLOOR + .025, -4.5));
                    diner.player.teleportTo(level, aisle.x, aisle.y, aisle.z, 0, 0);
                    ship.useStation(diner.player, ShipDeck.Station.MESS_SEAT_1);
                    test.assertTrue(diner.player.getVehicle() == ship && ship.messSeatOf(diner.player) == 0,
                        "Diner failed to sit at mess table on T" + tier);
                    test.assertTrue(ship.getControllingPassenger() == null, "Mess seat wrongly claimed helm control");
                    // Captain simultaneously takes helm with zero conflict
                    var helmStand = ship.deckPose().world(new Vec3(0, ShipDeck.floor(tier) + .025, plan.helm().z));
                    captain.player.teleportTo(level, helmStand.x, helmStand.y, helmStand.z, 0, 0);
                    ship.useStation(captain.player, ShipDeck.Station.HELM);
                    test.assertTrue(ship.getControllingPassenger() == captain.player, "Captain could not take helm while diner seated");
                    // Move & rotate ship: diner moves cleanly with the bench (matching ServerLevel.tickPassenger -> rideTick)!
                    for (int t = 0; t < 20; t++) {
                        ship.setPos(ship.getX() + .06, ship.getY(), ship.getZ() + .04);
                        ship.setYRot(ship.getYRot() + 1.5f);
                        ship.tick();
                        diner.player.rideTick();
                        captain.player.rideTick();
                    }
                    var expectedSeat = ship.deckPose().world(plan.interior().messSeats().get(0).pos().add(0, -.75, 0));
                    test.assertTrue(diner.player.position().distanceTo(expectedSeat) < .05,
                        "Seated diner drifted during ship motion on T" + tier);
                    // Dismount places diner safely in the lower-deck aisle, clear of table & hull walls!
                    diner.player.stopRiding();
                    var exitLocal = ship.deckPose().local(diner.player.position());
                    test.assertTrue(Math.abs(exitLocal.y - ShipDeck.HOLD_FLOOR) < .25 && Math.abs(exitLocal.x) < 1.85,
                        "Unsafe mess seat dismount on T" + tier + " local=" + exitLocal);
                    captain.player.stopRiding();
                } finally {
                    ship.discard();
                }
            }
        }
        test.succeed();
    }
}

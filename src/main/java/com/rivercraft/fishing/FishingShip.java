package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class FishingShip extends Boat implements HasCustomInventoryScreen {
    static final int RIG=54, WELL=61, ART=70, SOCKET=72, SIZE=87, CABINET_SIZE=9;
    private static EntityDataAccessor<Integer> integer(){return SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.INT);}
    static final EntityDataAccessor<Integer> TIER=integer(), HULL=integer(), COLOR=integer(), MODULES=integer(), ART_LEFT=integer(), ART_RIGHT=integer();
    static final EntityDataAccessor<Integer> RELIC=integer();
    private static final EntityDataAccessor<Integer> HELMSMAN=integer();
    private static final EntityDataAccessor<Integer> SLEEPER=integer();
    static final EntityDataAccessor<Integer> CHESTS=integer(), FLAG=integer();
    static final EntityDataAccessor<Boolean> GALLEY_LIT=SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.BOOLEAN);
    static final EntityDataAccessor<Boolean> CABINET_OPEN=SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.BOOLEAN);
    static final EntityDataAccessor<Boolean> ANCHORED=SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CAMPAIGN_SKIFF=SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.BOOLEAN);
    // Exact float heading avoids vanilla's 8-bit (1.40625 deg) packet yaw quantization across long hulls.
    static final EntityDataAccessor<Float> SYNC_YAW=SynchedEntityData.defineId(FishingShip.class,EntityDataSerializers.FLOAT);
    private static final java.util.List<EntityDataAccessor<Integer>> SEAT_IDS=java.util.List.of(
        HELMSMAN,integer(),integer(),integer(),integer(),integer());
    // Keep the original two frames and relic socket at their historical inventory indices.
    static int artSlot(int index){return ART + index + (index >= 2 ? 1 : 0);}
    private static final java.util.List<EntityDataAccessor<Integer>> EXTRA_FRAMES =
        java.util.stream.IntStream.range(2,16).mapToObj(i->integer()).toList();
    private static final EntityDataAccessor<Integer> SLEEPER_2=integer(),SLEEPER_3=integer(),SLEEPER_4=integer();
    private static final java.util.List<EntityDataAccessor<Integer>> BED_IDS=java.util.List.of(SLEEPER,SLEEPER_2,SLEEPER_3,SLEEPER_4);
    private static final java.util.List<EntityDataAccessor<Integer>> MESS_SEAT_IDS=java.util.List.of(integer(),integer(),integer(),integer());
    int frame(int i){return entityData.get(i==0?ART_LEFT:i==1?ART_RIGHT:EXTRA_FRAMES.get(i-2));}
    final SimpleContainer hold=new SimpleContainer(SIZE);
    final SimpleContainer cabinet=new SimpleContainer(CABINET_SIZE);
    final ShipGalley galley = new ShipGalley();
    final ShipLog log = new ShipLog();
    final ShipChart chart = new ShipChart();
    boolean autoWell;
    private net.minecraft.world.level.ChunkPos surveyedChunk;
    private long lastSurvey;
    private final int[] chestViewers = new int[2];
    private final float[] chestLid = new float[2], previousLid = new float[2];
    private int cabinetViewers;
    private float cabinetDoor, previousCabinetDoor;
    UUID owner;
    UUID campaignTeamId;
    private boolean customSail;
    private UUID shipId;
    private double anchorX,anchorZ;
    private double syncX,syncY,syncZ;
    private int syncSteps;
    private boolean syncedYawOnce;
    private ShipDeck.Pose previousDeck;
    private final java.util.Set<UUID> deckCrew=new java.util.HashSet<>();
    private Vec3 previousVoyagePosition;
    private final UUID[] savedSeats=new UUID[SEAT_IDS.size()];
    private int boardingSeat=-1;
    private boolean seatsSaved;
    private boolean boardingBed, renderResting;
    private int boardingBedIndex=-1,wakingBed=-1;
    private Entity wakingRider;
    private int boardingMessSeat=-1, leavingMessSeat=-1, leavingSeat=-1;
    private Entity leavingMessRider, leavingSeatRider;
    public FishingShip(EntityType<? extends Boat> type,Level level){super(type,level);hold.addListener(c->syncEquipment());}
    @Override protected void defineSynchedData(){
        super.defineSynchedData();
        entityData.define(RELIC,0);entityData.define(TIER,1);entityData.define(HULL,80);entityData.define(COLOR,15);entityData.define(MODULES,0);
        entityData.define(ART_LEFT,-1);entityData.define(ART_RIGHT,-1);entityData.define(ANCHORED,false);entityData.define(CAMPAIGN_SKIFF,false);
        entityData.define(CHESTS,0);entityData.define(FLAG,0);
        entityData.define(GALLEY_LIT,false);
        entityData.define(CABINET_OPEN,false);
        entityData.define(SYNC_YAW,Float.NaN);
        for(var seat:SEAT_IDS)entityData.define(seat,-1);
        for(var frame:EXTRA_FRAMES)entityData.define(frame,-1);
        for(var bed:BED_IDS)entityData.define(bed,-1);
        for(var mess:MESS_SEAT_IDS)entityData.define(mess,-1);
    }
    int tier(){return entityData.get(TIER);}
    int cargo(){return switch(tier()){case 2->27;case 3,4->54;default->9;};}
    int rigs(){return switch(tier()){case 2->3;case 3,4->7;default->0;};}
    int maxHull(){return tier()*80;}
    boolean canManage(Player p){return owner==null || owner.equals(p.getUUID()) || p.hasPermissions(2);}
    boolean has(Ships.Rig rig){return (entityData.get(MODULES)&(1<<rig.ordinal()))!=0;}
    boolean anchored(){return entityData.get(ANCHORED);}
    boolean hasAnchor(){return has(Ships.Rig.ANCHOR)||tier()==1&&entityData.get(CAMPAIGN_SKIFF);}
    int fishingBonus(){return (tier()-1)*10+(has(Ships.Rig.HOLDER)?3:0)+(entityData.get(RELIC)==1?3:0);}
    static int shipRelic(ItemStack stack){
        if(stack.is(RiverCraft.TROPHY_WATER.get()) || stack.is(OceanMaterials.PEARL.get()))return 1;
        if(stack.is(RiverCraft.TROPHY_LAVA.get()) || stack.is(OceanMaterials.RESIN.get()))return 2;
        if(stack.is(RiverCraft.TROPHY_VOID.get()) || stack.is(OceanMaterials.HEART.get()))return 3;
        return 0;
    }
    double rareWeightFactor(){
        return (has(Ships.Rig.LANTERN)?1.08:1)*(entityData.get(RELIC)==3?1.04:1);
    }
    double speedScale(){return (.78+.22*(tier()-1))*(has(Ships.Rig.SAIL)?1.12:1);}
    void dyeSail(DyeColor color){
        customSail=true;
        entityData.set(COLOR,color.getId());
    }
    void upgrade(){
        if(tier()>=4)return;
        entityData.set(TIER,tier()+1);
        if(!customSail)entityData.set(COLOR,(tier()==2?DyeColor.LIGHT_GRAY:DyeColor.BLACK).getId());
        entityData.set(HULL,maxHull());
        refreshDimensions();
    }
    boolean upgradeFits(){
        if(tier()>=4)return false;
        var probe=Ships.TYPE.get().create(level());
        if(probe==null)return false;
        while(probe.tier()<=tier())probe.upgrade();
        probe.setYRot(getYRot());
        probe.setPos(position());
        if(!ShipCollision.terrainClear(probe,probe.deckPose()))return false;
        var hull=probe.getBoundingBox();
        return !ShipCollision.hullOccupied(probe,hull,this)
            && level().getEntitiesOfClass(Boat.class,hull,boat->boat!=this).isEmpty();
    }
    void toggleAnchor(){if(!hasAnchor())return;anchorX=getX();anchorZ=getZ();entityData.set(ANCHORED,!anchored());}
    void rebaseAnchor(){anchorX=getX();anchorZ=getZ();}
    private void syncYawToClients(){
        if(entityData==null || !entityData.hasItem(SYNC_YAW) || level().isClientSide)return;
        float yaw=getYRot();
        if(Float.floatToRawIntBits(entityData.get(SYNC_YAW))!=Float.floatToRawIntBits(yaw))
            entityData.set(SYNC_YAW,yaw);
    }
    private void resetDeckMotion(){previousDeck=deckPose();deckCrew.clear();setOldPosAndRot();}
    void prepareLaunch(double x,double surface,double z){
        setPos(x,surface-ShipGeometry.PHYSICS_HEIGHT*.65,z);
        setDeltaMovement(Vec3.ZERO);
        syncYawToClients();
        resetDeckMotion();
    }
    @Override public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet){
        super.recreateFromPacket(packet);
        syncedYawOnce=false;
        float exact=entityData.get(SYNC_YAW);
        if(Float.isFinite(exact)){
            super.setYRot(exact);
            syncedYawOnce=true;
            if(entityData.hasItem(TIER))setBoundingBox(makeBoundingBox());
        }
        resetDeckMotion();
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport){
        syncX=x;syncY=y;syncZ=z;
        if(!isControlledByLocalInstance()){
            syncSteps=1;
            float exact=entityData!=null && entityData.hasItem(SYNC_YAW)?entityData.get(SYNC_YAW):Float.NaN;
            if(!Float.isFinite(exact)){
                super.setYRot(yaw);
                if(entityData!=null && entityData.hasItem(TIER))setBoundingBox(makeBoundingBox());
            }
        }
    }
    private void tickClientSync(){
        if(isControlledByLocalInstance()){syncSteps=0;return;}
        float exact=entityData.get(SYNC_YAW);
        if(Float.isFinite(exact) && Math.abs(Mth.wrapDegrees(exact-getYRot()))>1e-5f){
            super.setYRot(exact);
            if(entityData.hasItem(TIER))setBoundingBox(makeBoundingBox());
        }
        if(syncSteps>0){
            double nx=getX()+(syncX-getX())/syncSteps;
            double ny=getY()+(syncY-getY())/syncSteps;
            double nz=getZ()+(syncZ-getZ())/syncSteps;
            syncSteps--;
            setPos(nx,ny,nz);
        }
    }
    static int portrait(ItemStack stack){for(int i=0;i<16;i++)if(stack.is(RiverCraft.portraitAt(i)))return i;return -1;}
    private void syncEquipment(){
        if(level().isClientSide)return;
        int mask=0;
        for(int i=0;i<rigs();i++) for(var rig:Ships.Rig.values()) if(hold.getItem(RIG+i).is(rig.item.get()))mask|=1<<rig.ordinal();
        entityData.set(MODULES,mask);
        entityData.set(RELIC,has(Ships.Rig.CHARM)?shipRelic(hold.getItem(SOCKET)):0);
        if(!hasAnchor())entityData.set(ANCHORED,false);
        entityData.set(ART_LEFT,portrait(hold.getItem(ART)));entityData.set(ART_RIGHT,portrait(hold.getItem(ART+1)));
        for(int i=2;i<16;i++)entityData.set(EXTRA_FRAMES.get(i-2),portrait(hold.getItem(artSlot(i))));
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key.equals(TIER))refreshDimensions();
        else if(key.equals(SYNC_YAW) && level().isClientSide && !isControlledByLocalInstance()){
            float exact=entityData.get(SYNC_YAW);
            if(Float.isFinite(exact)){
                super.setYRot(exact);
                if(entityData.hasItem(TIER))setBoundingBox(makeBoundingBox());
                if(!syncedYawOnce){
                    syncedYawOnce=true;
                    yRotO=exact;
                    resetDeckMotion();
                }
            }
        }
    }
    @Override public EntityDimensions getDimensions(Pose pose){
        return EntityDimensions.scalable((float)(2*ShipDeck.plan(tier()).halfWidth()), ShipGeometry.PHYSICS_HEIGHT);
    }
    ShipDeck.Pose deckPose(){return new ShipDeck.Pose(position(),getYRot());}
    @Override protected net.minecraft.world.phys.AABB makeBoundingBox(){
        if(entityData==null || !entityData.hasItem(TIER))return super.makeBoundingBox();
        return hullBounds(deckPose());
    }
    net.minecraft.world.phys.AABB hullBounds(ShipDeck.Pose pose){
        var plan=ShipDeck.plan(tier());
        double x=0,z=0;
        for(var surface:plan.footprint()){
            for(double sx:new double[]{surface.minX,surface.maxX})for(double sz:new double[]{surface.minZ,surface.maxZ}){
                var point=pose.world(new Vec3(sx,0,sz)).subtract(pose.origin());
                x=Math.max(x,Math.abs(point.x));z=Math.max(z,Math.abs(point.z));
            }
        }
        var p=pose.origin();
        return new net.minecraft.world.phys.AABB(p.x-x,p.y,p.z-z,p.x+x,p.y+ShipGeometry.PHYSICS_HEIGHT,p.z+z);
    }
    @Override public void setYRot(float yaw){
        if(previousDeck!=null && isVehicle() && OceanMaterials.ocean(level())
            && Math.abs(Mth.wrapDegrees(yaw-getYRot()))>.01f
            && !canNavigate(new ShipDeck.Pose(position(),yaw)))return;
        super.setYRot(yaw);
        syncYawToClients();
        if(entityData!=null && entityData.hasItem(TIER))setBoundingBox(makeBoundingBox());
    }
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling(){
        return getBoundingBox().inflate(2.5,ShipDeck.plan(tier()).mastTop()+4.5,3.5);
    }
    @Override protected void positionRider(Entity rider,Entity.MoveFunction move){
        int bed=restingBed(rider);
        if(bed>=0 && rider instanceof Player player && hasPassenger(rider)){
            restPose(player);
            var point=deckPose().world(restHead(bed));
            move.accept(player,point.x,point.y,point.z);
            return;
        }
        int mess=messSeatOf(rider);
        if(mess>=0 && hasPassenger(rider)){
            var seats=ShipDeck.plan(tier()).interior().messSeats();
            if(mess<seats.size()){
                var seat=seats.get(mess);
                var point=deckPose().world(seat.pos().add(0,rider instanceof Player?-.75:rider.getMyRidingOffset(),0));
                move.accept(rider,point.x,point.y,point.z);
                return;
            }
        }
        int slot=seatOf(rider);
        if(slot<0 || !hasPassenger(rider))return;
        var seat=ShipDeck.plan(tier()).seats().get(slot);
        var point=deckPose().world(seat.add(0,rider instanceof Player?-.75:rider.getMyRidingOffset(),0));
        move.accept(rider,point.x,point.y,point.z);
    }
    // Boat otherwise adds deltaRotation and clamps the rider's yaw on both sides.
    @Override public void onPassengerTurned(Entity rider){}

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider){
        Vec3 safe=null;
        if(rider==wakingRider || isResting(rider)){
            int bed=rider==wakingRider?wakingBed:restingBed(rider);
            wakingRider=null;wakingBed=-1;
            safe=restExit(rider,Math.max(0,bed));
        }else if(rider==leavingMessRider || messSeatOf(rider)>=0){
            int mess=rider==leavingMessRider?leavingMessSeat:messSeatOf(rider);
            leavingMessRider=null;leavingMessSeat=-1;
            safe=messExit(rider,Math.max(0,mess));
        }else{
            var plan=ShipDeck.plan(tier());
            Vec3 seat;
            if(rider==leavingSeatRider && leavingSeat>=0 && leavingSeat<plan.seats().size()){
                seat=plan.seats().get(leavingSeat);
            }else{
                var local=deckPose().local(rider.position());
                seat=plan.seats().stream().min(java.util.Comparator.comparingDouble(local::distanceToSqr)).orElse(plan.helm());
            }
            leavingSeatRider=null;leavingSeat=-1;
            safe=freeDeckSpot(rider,plan.dismount(seat));
        }
        if(safe!=null){
            if(rider instanceof ServerPlayer sp){
                // ServerPlayer.dismountTo only calls setPos without sending a client position packet,
                // which otherwise leaves LocalPlayer at the seated Y (deck-0.29) and crouched until jumping.
                sp.setShiftKeyDown(false);
                sp.setPose(Pose.STANDING);
                if(sp.connection!=null)sp.connection.teleport(safe.x,safe.y,safe.z,sp.getYRot(),sp.getXRot());
            }
            return safe;
        }
        return super.getDismountLocationForPassenger(rider);
    }
    @Override public boolean canBeCollidedWith(){return !OceanMaterials.ocean(level()) && super.canBeCollidedWith();}
    @Override public boolean isPushable(){return !OceanMaterials.ocean(level()) && super.isPushable();}
    // Boat.tick calls push explicitly for entities in its broad tracking box.
    @Override public void push(Entity other){}
    boolean supports(Entity entity,ShipDeck.Pose pose){
        if(entity.isPassenger() || entity.isSpectator() || entity.noPhysics
            || entity instanceof Player player && player.getAbilities().flying)return false;
        return standingHeight(entity,pose,ShipDeck.BOARD_TOLERANCE,.13)>Double.NEGATIVE_INFINITY;
    }

    static FishingShip fishingPlatform(Player player) {
        if (!OceanMaterials.ocean(player.level()) || player.isSpectator()) return null;
        if (player.getVehicle() instanceof FishingShip ship) return ship.isAlive() ? ship : null;
        if (player.isPassenger() || player.isInWater() || player.getAbilities().flying || player.noPhysics) return null;
        var reach = ShipCollision.search(player.getBoundingBox(),ShipDeck.DECK_SEARCH_HEIGHT);
        for (var ship : player.level().getEntitiesOfClass(FishingShip.class,reach,FishingShip::isAlive)) {
            if (ship.atFishingDeck(player,ship.deckPose())) return ship;
            var previous = ship.previousDeck;
            if (previous != null && previous.origin().distanceToSqr(ship.position()) < .64
                && ship.atFishingDeck(player,previous)) return ship;
        }
        return null;
    }

    private boolean atFishingDeck(Player player,ShipDeck.Pose pose) {
        var feet = pose.local(player.position());
        for (var surface : ShipDeck.plan(tier()).surfaces()) {
            if (feet.x >= surface.minX && feet.x <= surface.maxX && feet.z >= surface.minZ && feet.z <= surface.maxZ
                && feet.y >= surface.maxY-.22 && feet.y <= surface.maxY+.44) return true;
        }
        return false;
    }
    private double standingHeight(Entity entity,ShipDeck.Pose pose,double down,double up){
        var feet=entity.getBoundingBox().deflate(.035,0,.035);
        double y=ShipDeck.plan(tier()).support(pose,feet,feet.minY,down,up);
        return Double.isNaN(y)?Double.NEGATIVE_INFINITY:y;
    }
    boolean hasDeckPlayers(){
        return OceanMaterials.ocean(level())&&!level().getEntitiesOfClass(Player.class,
            getBoundingBox().inflate(.1,ShipDeck.DECK_SEARCH_HEIGHT+2,.1),p->supports(p,deckPose())).isEmpty();
    }

    boolean hasOtherDeckPlayers(Player owner){
        var pose=deckPose();
        return !level().getEntitiesOfClass(Player.class,getBoundingBox().inflate(.4,ShipDeck.DECK_SEARCH_HEIGHT+2,.4),
            player->player!=owner && player.isAlive() && !player.isSpectator() && !player.noPhysics
                && standingHeight(player,pose,1.25,.14)>Double.NEGATIVE_INFINITY).isEmpty();
    }

    boolean nearHull(Vec3 point,double reach){
        var local=deckPose().local(point);
        var plan=ShipDeck.plan(tier());
        double top=tier()>=3?ShipDeck.crowsNestTop(tier())+1.0:ShipDeck.floor(tier())+.89;
        double dy=local.y-Mth.clamp(local.y,plan.bottom(),top);
        for(var section:plan.footprint()){
            double dx=local.x-Mth.clamp(local.x,section.minX,section.maxX);
            double dz=local.z-Mth.clamp(local.z,section.minZ,section.maxZ);
            if(dx*dx+dy*dy+dz*dz<=reach*reach)return true;
        }
        return false;
    }
    @Override public void move(MoverType type,Vec3 delta){
        if(!OceanMaterials.ocean(level())){super.move(type,delta);return;}
        if(anchored())delta=new Vec3(0,delta.y,0);
        else if(type==MoverType.SELF && getControllingPassenger()!=null)delta=delta.multiply(speedScale(),1,speedScale());
        if(delta.horizontalDistanceSqr()>1e-8
            && !canNavigate(new ShipDeck.Pose(position().add(delta.x,0,delta.z),getYRot())))
            delta=new Vec3(0,delta.y,0);
        if(type==MoverType.SELF && getControllingPassenger()==null && delta.horizontalDistanceSqr()<.0001){
            var pos=blockPosition();
            var water=level().getFluidState(pos);
            if(water.isSource() && water.is(net.minecraft.tags.FluidTags.WATER) && level().getFluidState(pos.above()).isEmpty()){
                double y=pos.getY()+water.getHeight(level(),pos)-ShipGeometry.PHYSICS_HEIGHT*.65;
                if(Math.abs(y-getY())<=.21){
                    delta=new Vec3(0,y-getY(),0);
                    setDeltaMovement(Vec3.ZERO);
                }
            }
        }
        // Keep the large tracking/picking box out of vanilla's axis-aligned movement sweep.
        // The hull check above already tests terrain and oriented hull overlap.
        setBoundingBox(EntityDimensions.scalable(.50f,ShipGeometry.PHYSICS_HEIGHT).makeBoundingBox(position()));
        try{super.move(type,delta);}
        finally{setBoundingBox(makeBoundingBox());}
    }
    private boolean canNavigate(ShipDeck.Pose pose){
        var next=hullBounds(pose);
        return ShipCollision.terrainClear(this,pose)
            && (ShipCollision.hullOccupied(this,getBoundingBox(),null) || !ShipCollision.hullOccupied(this,pose,next,null));
    }
    boolean afloat(){return isInWaterOrBubble() || level().getFluidState(blockPosition().below()).is(net.minecraft.tags.FluidTags.WATER);}
    @Override public void tick(){
        if(!OceanMaterials.ocean(level())){
            if(!level().isClientSide && isVehicle())ejectPassengers();
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.tick();
        if(!level().isClientSide){
            wakingRider=null;
            leavingMessRider=null;
            for(var rider:getPassengers()) {
                if(isResting(rider) && (!anchored() || !afloat() || !rider.isAlive()))rider.stopRiding();
            }
        }
        if(anchored()){
            setDeltaMovement(0,getDeltaMovement().y,0);
            if(!level().isClientSide && (Math.abs(getX()-anchorX)>.001||Math.abs(getZ()-anchorZ)>.001))setPos(anchorX,getY(),anchorZ);
        }
        if(level().isClientSide)tickClientSync();
        else syncYawToClients();
        carryDeckOccupants();
        if (level().isClientSide) {
            for (int i = 0; i < chestLid.length; i++) {
                previousLid[i] = chestLid[i];
                chestLid[i] = Mth.clamp(chestLid[i] + ((entityData.get(CHESTS) & 1 << i) == 0 ? -.13f : .13f),0,1);
            }
            previousCabinetDoor = cabinetDoor;
            cabinetDoor = Mth.clamp(cabinetDoor + (entityData.get(CABINET_OPEN) ? .14f : -.14f), 0f, 1f);
            if(tier()>=3 && entityData.get(GALLEY_LIT) && tickCount%9==0) {
                var stove=ShipDeck.plan(tier()).stations().get(ShipDeck.Station.GALLEY.ordinal());
                var smoke=deckPose().world(new Vec3(stove.minX+stove.getXsize()*.80,stove.maxY+.06,
                    stove.minZ+stove.getZsize()*.18));
                level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE,smoke.x,smoke.y,smoke.z,0,.025,0);
            }
        } else {
            if (previousVoyagePosition != null) log.travel(previousVoyagePosition,position(),afloat() && !anchored());
            previousVoyagePosition = position();
            if (tier() >= 2 && tickCount % 20 == 0
                && (!chunkPosition().equals(surveyedChunk) || level().getGameTime()-lastSurvey >= 100)
                && (getControllingPassenger() instanceof Player || hasDeckPlayers())) surveyChart();
            if (tier() >= 3) {
                galley.tick(level());
                entityData.set(GALLEY_LIT,galley.cooking());
            }
        }
        if(level().isClientSide && afloat() && !anchored() && net.minecraft.util.Mth.square(getX()-xo)+net.minecraft.util.Mth.square(getZ()-zo)>.003){
            var side=getLookAngle().yRot(1.57f).scale((random.nextBoolean()?1:-1)*ShipDeck.plan(tier()).halfWidth()*.92);
            level().addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH,getX()+side.x,getY()+.12,getZ()+side.z,side.x*.08,0,side.z*.08);
            if(tickCount%64==0 && tier()>1)level().playLocalSound(getX(),getY(),getZ(),Ships.SAIL_SOUND.get(),net.minecraft.sounds.SoundSource.NEUTRAL,.42f,.9f+random.nextFloat()*.2f,false);
            if(tickCount%93==0)level().playLocalSound(getX(),getY(),getZ(),Ships.CREAK.get(),net.minecraft.sounds.SoundSource.NEUTRAL,.35f,.8f+random.nextFloat()*.3f,false);
        }
    }

    void surveyChart() {
        if (!(level() instanceof net.minecraft.server.level.ServerLevel sea) || !OceanMaterials.ocean(sea)) return;
        surveyedChunk = chunkPosition();
        lastSurvey = sea.getGameTime();
        chart.survey(sea,surveyedChunk);
    }

    void recordCatch(ServerPlayer player,ItemStack catchStack) {
        if (catchStack.isEmpty()) return;
        log.catchFish(catchStack);
        if (!autoWell || !has(Ships.Rig.WELL) || !canManage(player) || !catchStack.is(ShipMenu.FISH)) return;
        for (int slot = WELL; slot < ART; slot++) {
            var current = hold.getItem(slot);
            if (!ItemStack.isSameItemSameTags(current,catchStack) || current.getCount() >= current.getMaxStackSize()) continue;
            current.grow(1);
            hold.setChanged();
            catchStack.shrink(1);
            return;
        }
        for (int slot = WELL; slot < ART; slot++) {
            if (!hold.getItem(slot).isEmpty()) continue;
            hold.setItem(slot,catchStack.split(1));
            return;
        }
    }

    @Override public void teleportTo(double x,double y,double z) {
        super.teleportTo(x,y,z);
        syncYawToClients();
        previousVoyagePosition = null;
    }
    @Override public boolean teleportTo(net.minecraft.server.level.ServerLevel level,double x,double y,double z,
        java.util.Set<net.minecraft.world.entity.RelativeMovement> relative,float yaw,float pitch) {
        boolean moved = super.teleportTo(level,x,y,z,relative,yaw,pitch);
        if (moved) {syncYawToClients();previousVoyagePosition = null;}
        return moved;
    }
    private void carryDeckOccupants(){
        var now=deckPose();
        var before=previousDeck;
        previousDeck=now;
        if(before==null || before.origin().distanceToSqr(now.origin())>4){deckCrew.clear();return;}
        boolean moving=before.origin().distanceToSqr(now.origin())>=1e-9
            || Math.abs(Mth.wrapDegrees(before.yaw()-now.yaw()))>=1e-4;
        var search=hullBounds(before).inflate(.45,ShipDeck.DECK_SEARCH_HEIGHT+1.5,.45);
        for(var item:level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,search)){
            if(!item.isAlive() || item.getDeltaMovement().y>.02)continue;
            // Accept a swept landing from above without pulling submerged drops up through the hull.
            double fallen=Math.max(0,item.yo-item.getY());
            double height=standingHeight(item,before,.045,Math.min(.60,fallen+.06));
            if(!Double.isFinite(height))continue;
            if(item.getY()<height-.08 && item.yo<height-.045)continue;
            double dip=height-item.getY();
            if(!moving){
                // Gently resolve tiny sub-deck embedding (e.g. packet 1/4096 Y rounding) without causing a visual bounce.
                if(dip>1e-7 && dip<=.045){
                    item.setPos(item.getX(),height,item.getZ());
                    item.yo=height;
                    item.yOld=height;
                    item.setOnGround(true);
                    var velocity=item.getDeltaMovement();
                    if(velocity.y<0)item.setDeltaMovement(velocity.x,0,velocity.z);
                }
                continue;
            }
            double restY=dip>0 && dip<=.045?height:Math.max(item.getY(),height);
            var target=now.world(before.local(new Vec3(item.getX(),restY,item.getZ())));
            item.setPos(target);
            item.setOnGround(true);
            var velocity=item.getDeltaMovement();
            if(velocity.y<0)item.setDeltaMovement(velocity.x,0,velocity.z);
        }
        var crew=new java.util.HashSet<UUID>();
        for(var player:level().getEntitiesOfClass(Player.class,search,
            p->p.isAlive() && !p.isInWater() && p.isLocalPlayer()==level().isClientSide)){
            boolean grounded=supports(player,before);
            boolean jumping=!grounded && deckCrew.contains(player.getUUID()) && !player.onGround()
                && !player.isPassenger() && !player.isSpectator() && !player.noPhysics && !player.getAbilities().flying
                && standingHeight(player,before,1.40,.13)>Double.NEGATIVE_INFINITY;
            if(!grounded && !jumping)continue;
            crew.add(player.getUUID());
            if(!moving)continue;
            var target=now.world(before.local(player.position()));
            var delta=target.subtract(player.position());
            if(delta.lengthSqr()>.000001){
                boolean wasOnGround=player.onGround();
                ShipMotion.carryPlayer(this,player,delta);
                if(wasOnGround && supports(player,now))player.setOnGround(true);
            }
        }
        deckCrew.clear();
        deckCrew.addAll(crew);
    }
    @Override public void openCustomInventoryScreen(Player player){
        if(!OceanMaterials.ocean(level())){Ships.oceanRequired(player);return;}
        if(player instanceof ServerPlayer sp && canManage(player)) Ships.open(sp,this,null,isOwnedBy(player));
    }
    boolean isOwnedBy(Player player){return player.getUUID().equals(owner);}
    UUID campaignTeam(){return campaignTeamId;}
    void campaignTeam(UUID team){campaignTeamId=team;entityData.set(CAMPAIGN_SKIFF,team!=null);}
    int hull(){return entityData.get(HULL);}
    void campaignRepair(){entityData.set(HULL,Math.min(maxHull(),entityData.get(HULL)+35));}
    boolean stopped(){return getDeltaMovement().horizontalDistanceSqr()<.0001
        && (!OceanMaterials.ocean(level()) || net.minecraft.util.Mth.square(getX()-xo)+net.minecraft.util.Mth.square(getZ()-zo)<.0001);}
    @Override protected boolean canAddPassenger(Entity rider){
        if(boardingBed)return rider instanceof Player && tier()>=3 && availableBed(boardingBedIndex) && anchored();
        if(boardingMessSeat>=0)return OceanMaterials.ocean(level()) && tier()>=3 && availableMessSeat(boardingMessSeat)
            && super.canAddPassenger(rider);
        return OceanMaterials.ocean(level()) && boardingSeat>=0 && availableSeat(boardingSeat)
            && super.canAddPassenger(rider);
    }
    private int seatCapacity(){return ShipDeck.plan(tier()).seats().size();}
    private int messSeatCapacity(){return ShipDeck.plan(tier()).interior().messSeats().size();}
    @Override protected int getMaxPassengers(){return seatCapacity()+(tier()>=3?BED_IDS.size()+MESS_SEAT_IDS.size():0);}
    private boolean availableSeat(int seat){
        return seat>=0 && seat<seatCapacity() && entityData.get(SEAT_IDS.get(seat))<0;
    }
    private boolean availableBed(int bed){return bed>=0 && bed<BED_IDS.size() && entityData.get(BED_IDS.get(bed))<0;}
    private boolean availableMessSeat(int seat){
        return seat>=0 && seat<messSeatCapacity() && seat<MESS_SEAT_IDS.size() && entityData.get(MESS_SEAT_IDS.get(seat))<0;
    }
    private int seatOf(Entity rider){
        for(int i=0;i<seatCapacity();i++)if(entityData.get(SEAT_IDS.get(i))==rider.getId())return i;
        return -1;
    }
    int messSeatOf(Entity rider){
        for(int i=0;i<MESS_SEAT_IDS.size();i++)if(entityData.get(MESS_SEAT_IDS.get(i))==rider.getId())return i;
        return -1;
    }
    @Override public LivingEntity getControllingPassenger(){
        if(!OceanMaterials.ocean(level()))return null;
        int id=entityData.get(HELMSMAN);
        for(var rider:getPassengers())if(rider.getId()==id && rider instanceof LivingEntity living)return living;
        return null;
    }
    @Override protected void addPassenger(Entity rider){
        super.addPassenger(rider);
        if(!level().isClientSide){
            if(boardingBed)entityData.set(BED_IDS.get(boardingBedIndex),rider.getId());
            else if(boardingMessSeat>=0){
                entityData.set(MESS_SEAT_IDS.get(boardingMessSeat),rider.getId());
            }else{
                int slot=ShipSeatAssignments.choose(boardingSeat,seatsSaved,savedSeats,rider.getUUID(),
                    seatCapacity(),this::availableSeat);
                if(slot>=0){
                    entityData.set(SEAT_IDS.get(slot),rider.getId());
                    savedSeats[slot]=null;
                }
            }
        }
        resetDeckMotion();
    }
    @Override protected void removePassenger(Entity rider){
        int slot=seatOf(rider),bed=restingBed(rider),mess=messSeatOf(rider);
        Vec3 clientExit=null;
        if(level().isClientSide && rider instanceof Player player && player.isLocalPlayer()){
            if(bed>=0)clientExit=restExit(player,bed);
            else if(mess>=0)clientExit=messExit(player,mess);
            else if(slot>=0){
                var plan=ShipDeck.plan(tier());
                if(slot<plan.seats().size())clientExit=freeDeckSpot(player,plan.dismount(plan.seats().get(slot)));
            }else{
                var plan=ShipDeck.plan(tier());
                var local=deckPose().local(player.position());
                var nearest=plan.seats().stream().min(java.util.Comparator.comparingDouble(local::distanceToSqr)).orElse(plan.helm());
                clientExit=freeDeckSpot(player,plan.dismount(nearest));
            }
        }
        if(rider instanceof Player player && (bed>=0 ||
            level().isClientSide && player.getForcedPose()==Pose.SLEEPING)){
            wakingRider=rider;wakingBed=bed;
            player.setForcedPose(null);
            player.setPose(Pose.STANDING);
            if(!level().isClientSide && bed>=0)entityData.set(BED_IDS.get(bed),-1);
        }
        if(mess>=0){
            leavingMessRider=rider;leavingMessSeat=mess;
            if(!level().isClientSide)entityData.set(MESS_SEAT_IDS.get(mess),-1);
        }
        if(slot>=0){
            leavingSeatRider=rider;leavingSeat=slot;
        }
        super.removePassenger(rider);
        if(!level().isClientSide && slot>=0){
            entityData.set(SEAT_IDS.get(slot),-1);
            savedSeats[slot]=null;
            if(slot==0)setInput(false,false,false,false);
        }
        if(level().isClientSide && rider instanceof Player player && player.isLocalPlayer()){
            if(clientExit!=null){
                player.setPos(clientExit.x,clientExit.y,clientExit.z);
                player.setOldPosAndRot();
                player.setDeltaMovement(Vec3.ZERO);
            }
            player.setShiftKeyDown(false);
            player.setPose(Pose.STANDING);
        }
        resetDeckMotion();
    }
    private int restingBed(Entity rider){
        for(int i=0;i<BED_IDS.size();i++)if(entityData.get(BED_IDS.get(i))==rider.getId())return i;
        return -1;
    }
    boolean isResting(Entity rider){return restingBed(rider)>=0;}

    static void restLogout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){
        var player=event.getEntity();
        if(player.getVehicle() instanceof FishingShip ship && ship.isResting(player))player.stopRiding();
    }
    void renderRestingRider(){renderResting=true;}
    @Override public boolean shouldRiderSit(){
        if(!renderResting)return super.shouldRiderSit();
        renderResting=false;
        return false;
    }

    Vec3 restHead(Entity rider){return restHead(Math.max(0,restingBed(rider)));}
    Vec3 restHead(int index){
        var bed=ShipDeck.plan(tier()).berth(index);
        return new Vec3(bed.getCenter().x,bed.minY+bed.getYsize()*.89,bed.maxZ-.32);
    }

    private void restPose(Player player){
        if(player.getForcedPose()!=Pose.SLEEPING)player.setForcedPose(Pose.SLEEPING);
        if(player.getPose()!=Pose.SLEEPING)player.setPose(Pose.SLEEPING);
        player.setYBodyRot(getYRot()+90);
        player.yBodyRotO=player.yBodyRot;
        player.resetFallDistance();
    }

    UUID shipId(){if(shipId==null)shipId=UUID.randomUUID();return shipId;}
    UUID peekShipId(){return shipId;}
    void regenerateShipId(){shipId=UUID.randomUUID();}
    net.minecraft.network.chat.Component displayNameForRespawn(){
        return hasCustomName()?getCustomName():Ships.msg("tier"+tier());
    }
    Vec3 respawnSpot(LivingEntity player){
        if(tier()<3 || !isAlive() || isRemoved() || !afloat())return null;
        for(int bed=0;bed<BED_IDS.size();bed++){
            var spot=restExit(player,bed);
            if(spot!=null)return spot;
        }
        return null;
    }

    private Vec3 messExit(LivingEntity rider,int seatIndex){
        var seats=ShipDeck.plan(tier()).interior().messSeats();
        if(seatIndex<0 || seatIndex>=seats.size())return null;
        var seat=seats.get(seatIndex);
        var candidates=new java.util.ArrayList<Vec3>();
        candidates.add(seat.dismount());
        double z=seat.pos().z;
        candidates.add(new Vec3(0,ShipDeck.HOLD_FLOOR+.025,z));
        candidates.add(new Vec3(0,ShipDeck.HOLD_FLOOR+.025,z-.75));
        candidates.add(new Vec3(0,ShipDeck.HOLD_FLOOR+.025,z+.75));
        candidates.add(new Vec3(seat.dismount().x,ShipDeck.HOLD_FLOOR+.025,z-.95));
        candidates.add(new Vec3(seat.dismount().x,ShipDeck.HOLD_FLOOR+.025,z+.95));
        return freeDeckSpot(rider,candidates);
    }

    private Vec3 restExit(LivingEntity player,int bed){
        var berth=ShipDeck.plan(tier()).berth(bed);
        double aisle=berth.getCenter().x<0?-.52:.52;
        var candidates=new java.util.ArrayList<Vec3>();
        for(double z:new double[]{berth.getCenter().z,berth.minZ+.38,berth.maxZ-.38})
            for(double x:new double[]{aisle,0})candidates.add(new Vec3(x,ShipDeck.HOLD_FLOOR+.025,z));
        return freeDeckSpot(player,candidates);
    }

    boolean beginRest(ServerPlayer player){
        for(int bed=0;bed<BED_IDS.size();bed++)if(availableBed(bed))return beginRest(player,bed);
        return beginRest(player,-1);
    }
    boolean beginRest(ServerPlayer player,int bed){
        if(tier()<3 || !canManage(player) || !player.isAlive() || player.isPassenger() || player.getForcedPose()!=null
            || FishingShip.fishingPlatform(player)!=this){
            player.displayClientMessage(Ships.msg("rest_access"),true);
            return false;
        }
        if(!availableBed(bed)){
            player.displayClientMessage(Ships.msg("rest_busy"),true);
            return false;
        }
        if(!anchored() || !afloat() || !stopped() || getControllingPassenger()!=null){
            player.displayClientMessage(Ships.msg("rest_anchor"),true);
            return false;
        }
        if(restExit(player,bed)==null){
            player.displayClientMessage(Ships.msg("rest_blocked"),true);
            return false;
        }
        boardingBed=true;boardingBedIndex=bed;
        try{
            if(!player.startRiding(this))return false;
            positionRider(player,Entity::setPos);
            if(ShipRespawn.bind(player,this)){
                player.sendSystemMessage(Ships.msg("respawn_set",displayNameForRespawn()));
            }
            player.displayClientMessage(Ships.msg("rest_exit"),true);
            return true;
        }finally{boardingBed=false;boardingBedIndex=-1;}
    }
    void useStation(ServerPlayer player,ShipDeck.Station station){
        if(station.boardingSide()!=0 && !player.isShiftKeyDown()){
            boardFromWater(player,station.boardingSide());
            return;
        }
        if (!player.isShiftKeyDown() && station.page() != null) {
            if (canManage(player) && station.page().available(this)) Ships.openCabin(player,this,station.page());
            else player.displayClientMessage(Ships.msg(canManage(player) ? "cabin_module" : "station_owner"),true);
            return;
        }
        if (!player.isShiftKeyDown() && station.messSeatIndex()>=0) {
            int messIndex=station.messSeatIndex();
            boolean aboard=standingHeight(player,deckPose(),.44,.28)>Double.NEGATIVE_INFINITY
                || previousDeck!=null && standingHeight(player,previousDeck,.44,.28)>Double.NEGATIVE_INFINITY;
            if(!aboard){
                player.displayClientMessage(Ships.msg("station_deck"),true);
                return;
            }
            if(!availableMessSeat(messIndex)){
                player.displayClientMessage(Ships.msg("station_bench_busy"),true);
                return;
            }
            boardingMessSeat=messIndex;
            try{
                if(player.startRiding(this)){
                    var seat=ShipDeck.plan(tier()).interior().messSeats().get(messIndex);
                    float facing=getYRot()+seat.localYaw();
                    player.setYRot(facing);
                    player.setYHeadRot(facing);
                    player.setYBodyRot(facing);
                    positionRider(player,Entity::setPos);
                }else player.displayClientMessage(Ships.msg("station_seat"),true);
            }finally{
                boardingMessSeat=-1;
            }
            return;
        }
        if (!player.isShiftKeyDown() && station.bedIndex()>=0) {
            beginRest(player,station.bedIndex());
            return;
        }
        if (!player.isShiftKeyDown() && station == ShipDeck.Station.HATCH) {
            useHoldLadder(player);
            return;
        }
        if (!player.isShiftKeyDown() && station == ShipDeck.Station.CROWS_NEST) {
            useCrowsNest(player);
            return;
        }
        if (!player.isShiftKeyDown() && station == ShipDeck.Station.WORKBENCH) {
            if(CampaignEvents.tryCraftCorsair(player))return;
            Ships.openWorkbench(player,this);
            return;
        }
        int slot=station.seat();
        if(slot==0&&tier()==4&&!CampaignEvents.hasVictory(player)){
            player.displayClientMessage(Component.translatable("campaign.rivercraft.message.need_victory"),true);return;
        }
        if(slot<0 || player.isShiftKeyDown()){
            if(canManage(player))Ships.open(player,this,null,isOwnedBy(player),
                player.isShiftKeyDown() ? -1 : station == ShipDeck.Station.HOLD ? 0 : station == ShipDeck.Station.CABIN_CHEST ? 1 : -1);
            else player.displayClientMessage(Ships.msg("station_owner"),true);
            return;
        }
        boolean aboard=standingHeight(player,deckPose(),.44,.28)>Double.NEGATIVE_INFINITY
            || previousDeck!=null && standingHeight(player,previousDeck,.44,.28)>Double.NEGATIVE_INFINITY;
        if(!aboard){
            player.displayClientMessage(Ships.msg("station_deck"),true);
            return;
        }
        if(!availableSeat(slot)){
            player.displayClientMessage(Ships.msg(slot==0?"station_helm_busy":"station_bench_busy"),true);
            return;
        }
        seatsSaved=true;
        boardingSeat=slot;
        try{
            if(player.startRiding(this)){
                if(slot>0){
                    var seat=ShipDeck.plan(tier()).seats().get(slot);
                    float facing=getYRot()+(seat.x>=0?90f:-90f);
                    player.setYRot(facing);
                    player.setYHeadRot(facing);
                    player.setYBodyRot(facing);
                }
            }else player.displayClientMessage(Ships.msg("station_seat"),true);
        }finally{
            boardingSeat=-1;
        }
    }

    private void useCrowsNest(ServerPlayer player){
        if(tier()<3)return;
        var plan=ShipDeck.plan(tier());
        double deck=ShipDeck.floor(tier()), nestTop=ShipDeck.crowsNestTop(tier());
        double localY=deckPose().local(player.position()).y;
        boolean climbingUp=localY<(deck+nestTop)*.5;
        double targetY=(climbingUp?nestTop:deck)+.025;
        var candidates=climbingUp
            ?java.util.List.of(
                new Vec3(0,targetY,plan.mastZ()-1.22),
                new Vec3(-.72,targetY,plan.mastZ()-1.22),
                new Vec3(.72,targetY,plan.mastZ()-1.22),
                new Vec3(-.76,targetY,plan.mastZ()-.55),
                new Vec3(.76,targetY,plan.mastZ()-.55))
            :java.util.List.of(
                new Vec3(0,targetY,plan.mastZ()-.72),
                new Vec3(-.55,targetY,plan.mastZ()-.72),
                new Vec3(.55,targetY,plan.mastZ()-.72));
        var point=freeDeckSpot(player,candidates);
        if(point==null){
            player.displayClientMessage(Ships.msg("hold_blocked"),true);
            return;
        }
        player.teleportTo(point.x,point.y,point.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        level().playSound(null,point.x,point.y,point.z,SoundEvents.LADDER_STEP,getSoundSource(),.75f,1f);
        resetDeckMotion();
    }

    private void useHoldLadder(ServerPlayer player){
        double localY=deckPose().local(player.position()).y;
        boolean down=localY>(ShipDeck.floor(tier())+ShipDeck.HOLD_FLOOR)*.5;
        var target=down?new Vec3(0,ShipDeck.HOLD_FLOOR+.025,ShipDeck.lowerLandingZ(tier()))
            :new Vec3(0,ShipDeck.floor(tier())+.025,ShipDeck.upperLandingZ(tier()));
        var point=freeDeckSpot(player,java.util.List.of(target,target.add(0,0,.42)));
        if(point==null){
            player.displayClientMessage(Ships.msg("hold_blocked"),true);
            return;
        }
        player.teleportTo(point.x,point.y,point.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private void boardFromWater(ServerPlayer player,int side){
        var feet=player.blockPosition();
        boolean water=player.isInWater() || player.level().getFluidState(feet).is(net.minecraft.tags.FluidTags.WATER)
            || player.level().getFluidState(feet.below()).is(net.minecraft.tags.FluidTags.WATER);
        if(player.isPassenger() || !water || player.getY()>getY()+ShipDeck.floor(tier())+.13){
            player.displayClientMessage(Ships.msg("station_board_water"),true);
            return;
        }
        var plan=ShipDeck.plan(tier());
        var landing=plan.boarding(side);
        var point=freeDeckSpot(player,java.util.List.of(landing,landing.add(-side*.56,0,0),
            landing.add(-side*.35,0,.45),landing.add(-side*.35,0,-.45)));
        if(point==null){
            player.displayClientMessage(Ships.msg("station_board_blocked"),true);
            return;
        }
        player.teleportTo(point.x,point.y,point.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private Vec3 freeDeckSpot(LivingEntity rider,java.util.List<Vec3> candidates){
        var pose=deckPose();
        var plan=ShipDeck.plan(tier());
        for(var local:candidates){
            if(Double.isNaN(plan.support(local.x,local.y,local.z)))continue;
            var point=pose.world(local);
            var body=EntityDimensions.scalable(rider instanceof Player?.6f:rider.getBbWidth(),Math.max(1.8f,rider.getBbHeight())).makeBoundingBox(point);
            if(!level().getWorldBorder().isWithinBounds(point.x,point.z)
                || level().getBlockCollisions(rider,body).iterator().hasNext())continue;
            if(ShipCollision.deckShapes(this,body).stream().anyMatch(shape->shape.bounds().intersects(body)))continue;
            if(!level().getEntities(rider,body,e->e!=this && e.isAlive() && !e.isSpectator()).isEmpty())continue;
            return point;
        }
        return null;
    }
    @Override protected net.minecraft.network.chat.Component getTypeName(){return Ships.msg("tier"+tier());}
    @Override public InteractionResult interact(Player p,InteractionHand hand){
        boolean pack=hand==InteractionHand.MAIN_HAND && p.getMainHandItem().isEmpty()
            && (level().isClientSide || isOwnedBy(p));
        if(!OceanMaterials.ocean(level()) && !(p.isSecondaryUseActive() && pack)){
            Ships.oceanRequired(p);
            return InteractionResult.FAIL;
        }
        if(p.isSecondaryUseActive() && canManage(p)){
            if(p instanceof ServerPlayer sp)Ships.open(sp,this,null,pack);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }
    @Override public boolean hurt(DamageSource src,float amount){
        if(isRemoved()||isInvulnerableTo(src)||amount<=0)return false;
        if(!level().isClientSide){
            entityData.set(HULL,Math.max(0,entityData.get(HULL)-Mth.ceil(amount*(entityData.get(RELIC)==2?.88f:1f))));
            setHurtTime(10);setHurtDir(-getHurtDir());
            if(entityData.get(HULL)==0)kill();
        }
        return true;
    }
    @Override public void remove(RemovalReason reason){
        if(!level().isClientSide && !isRemoved())for(var rider:getPassengers())if(isResting(rider))rider.stopRiding();
        if(reason==RemovalReason.KILLED && !isRemoved() && !level().isClientSide && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            Containers.dropContents(level(),this,hold);
            Containers.dropContents(level(),this,cabinet);
            Containers.dropContents(level(),this,galley);
        }
        super.remove(reason);
    }

    void chestViewer(int chest, int change) {
        if (level().isClientSide || chest < 0 || chest >= chestViewers.length) return;
        chestViewers[chest] = Math.max(0, chestViewers[chest] + change);
        entityData.set(CHESTS,(chestViewers[0] > 0 ? 1 : 0) | (chestViewers[1] > 0 ? 2 : 0));
    }

    float lid(int chest, float partial) { return Mth.lerp(partial,previousLid[chest],chestLid[chest]); }

    void cabinetViewer(int change) {
        if (level().isClientSide) return;
        cabinetViewers = Math.max(0, cabinetViewers + change);
        entityData.set(CABINET_OPEN, cabinetViewers > 0);
    }

    float cabinetDoor(float partial) { return Mth.lerp(partial, previousCabinetDoor, cabinetDoor); }

    boolean repair(ServerPlayer player) {
        if (entityData.get(HULL) >= maxHull()) {
            player.displayClientMessage(Ships.msg("cabin_hull_full"),true);
            return false;
        }
        if (!player.isCreative()) {
            int slot = player.getInventory().findSlotMatchingItem(new ItemStack(OceanMaterials.RESIN.get()));
            if (slot < 0) {
                player.displayClientMessage(Ships.msg("materials"),true);
                return false;
            }
            player.getInventory().removeItem(slot,1);
            player.getInventory().setChanged();
        }
        entityData.set(HULL,Math.min(maxHull(),entityData.get(HULL)+40));
        log.repairs++;
        return true;
    }
    @Override protected void checkFallDamage(double y,boolean ground,BlockState state,BlockPos pos){
        if(ground && fallDistance>3 && !level().isClientSide)hurt(damageSources().fall(),fallDistance);
        if(ground || isInWaterOrBubble())resetFallDistance();else if(y<0)fallDistance-=(float)y;
    }
    @Override public Item getDropItem(){return Ships.KIT.get();}
    @Override protected void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putBoolean("DeckSeats",true);
        var seats=new CompoundTag();
        for(var rider:getPassengers()){
            int slot=seatOf(rider);
            if(slot>=0)seats.putUUID(Integer.toString(slot),rider.getUUID());
        }
        tag.put("ShipSeats",seats);
        tag.putBoolean("CustomSail",customSail);
        tag.putInt("Tier",tier());tag.putInt("Hull",entityData.get(HULL));tag.putInt("Sail",entityData.get(COLOR));
        tag.putBoolean("Anchored",anchored());tag.putDouble("AnchorX",anchorX);tag.putDouble("AnchorZ",anchorZ);
        if(owner!=null)tag.putUUID("Captain",owner);
        if(campaignTeamId!=null)tag.putUUID("CampaignTeam",campaignTeamId);
        tag.putUUID("ShipId",shipId());
        var items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for(int i=0;i<SIZE;i++)items.set(i,hold.getItem(i));
        ContainerHelper.saveAllItems(tag,items);
        var cabItems=NonNullList.withSize(CABINET_SIZE,ItemStack.EMPTY);
        for(int i=0;i<CABINET_SIZE;i++)cabItems.set(i,cabinet.getItem(i));
        var cabTag=new CompoundTag();
        ContainerHelper.saveAllItems(cabTag,cabItems);
        tag.put("CaptainCabinet",cabTag);
        tag.put("Galley",galley.save());
        tag.put("Voyage",log.save());
        tag.putInt("Flag",entityData.get(FLAG));
        tag.putBoolean("AutoWell",autoWell);
        chart.save(tag);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        seatsSaved=tag.getBoolean("DeckSeats");
        var seats=tag.getCompound("ShipSeats");
        for(int i=0;i<savedSeats.length;i++){
            String key=Integer.toString(i);
            savedSeats[i]=seats.hasUUID(key)?seats.getUUID(key):null;
        }
        if(savedSeats[0]==null && tag.hasUUID("Helmsman"))savedSeats[0]=tag.getUUID("Helmsman");
        entityData.set(TIER,Mth.clamp(tag.getInt("Tier"),1,4));
        entityData.set(HULL,tag.contains("Hull")?Mth.clamp(tag.getInt("Hull"),1,maxHull()):maxHull());
        entityData.set(COLOR,tag.contains("Sail")?tag.getInt("Sail")&15:15);
        customSail=tag.contains("CustomSail")?tag.getBoolean("CustomSail"):tier()>1 && tag.contains("Sail");
        owner=tag.hasUUID("Captain")?tag.getUUID("Captain"):null;
        campaignTeamId=tag.hasUUID("CampaignTeam")?tag.getUUID("CampaignTeam"):null;
        entityData.set(CAMPAIGN_SKIFF,campaignTeamId!=null);
        shipId=tag.hasUUID("ShipId")?tag.getUUID("ShipId"):UUID.randomUUID();
        var items=NonNullList.withSize(SIZE,ItemStack.EMPTY);ContainerHelper.loadAllItems(tag,items);
        for(int i=0;i<SIZE;i++)hold.setItem(i,items.get(i));
        var cabItems=NonNullList.withSize(CABINET_SIZE,ItemStack.EMPTY);
        if(tag.contains("CaptainCabinet",10))ContainerHelper.loadAllItems(tag.getCompound("CaptainCabinet"),cabItems);
        for(int i=0;i<CABINET_SIZE;i++)cabinet.setItem(i,cabItems.get(i));
        galley.load(tag.getCompound("Galley"));
        log.load(tag.getCompound("Voyage"));
        entityData.set(FLAG,ShipFlags.valid(tag.getInt("Flag")));
        autoWell = tag.getBoolean("AutoWell");
        chart.load(tag);
        surveyedChunk = null;
        anchorX=tag.getDouble("AnchorX");anchorZ=tag.getDouble("AnchorZ");entityData.set(ANCHORED,hasAnchor()&&tag.getBoolean("Anchored"));
        syncYawToClients();
    }
}

package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.RegistryObject;

final class Ships {
    static final RegistryObject<EntityType<FishingShip>> TYPE=RiverCraft.ENTITIES.register("fishing_ship",()->EntityType.Builder.<FishingShip>of(FishingShip::new,MobCategory.MISC).sized(1.45f,.65f).clientTrackingRange(12).updateInterval(1).build("rivercraft:fishing_ship"));
    static final RegistryObject<MenuType<ShipMenu>> MENU=RiverCraft.MENUS.register("ship",()->IForgeMenuType.create(ShipMenu::new));
    static final RegistryObject<MenuType<ShipCabinMenu>> CABIN=RiverCraft.MENUS.register("ship_cabin",()->IForgeMenuType.create(ShipCabinMenu::new));
    static final RegistryObject<Item> COMPASS = RiverCraft.ITEMS.register("astral_compass",ShipCompass::new);
    static final RegistryObject<Block> YARD=RiverCraft.BLOCKS.register("shipyard",Yard::new);
    static final RegistryObject<Item> YARD_ITEM=RiverCraft.ITEMS.register("shipyard",()->new BlockItem(YARD.get(),new Item.Properties()));
    static final RegistryObject<Item> KIT=RiverCraft.ITEMS.register("skiff",()->new ShipKit(1));
    static final RegistryObject<Item> CUTTER=RiverCraft.ITEMS.register("fishing_cutter",()->new ShipKit(2));
    static final RegistryObject<Item> WANDERER=RiverCraft.ITEMS.register("abyss_wanderer",()->new ShipKit(3));
    static final RegistryObject<Item> CORSAIR=RiverCraft.ITEMS.register("midnight_corsair",()->new ShipKit(4));
    static Item kit(int tier){return switch(tier){case 2->CUTTER.get();case 3->WANDERER.get();case 4->CORSAIR.get();default->KIT.get();};}
    static RegistryObject<Item> item(String name){return RiverCraft.ITEMS.register(name,()->new Item(new Item.Properties().stacksTo(1)));}
    static final RegistryObject<Item> CUTTER_PLAN=item("cutter_plan"), ABYSS_PLAN=item("abyss_plan");
    enum Rig {
        ANCHOR("ship_anchor"),SAIL("reinforced_sail"),SONAR("fish_sonar"),WELL("fish_well"),LANTERN("astral_lantern"),HOLDER("rod_holder"),CHARM("ship_charm");
        final RegistryObject<Item> item;
        Rig(String id){item=id.equals("fish_sonar")?RiverCraft.ITEMS.register(id,()->new Item(new Item.Properties().stacksTo(1)){
            @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flags){
                lines.add(msg("sonar_install"));
                lines.add(msg("sonar_help"));
            }
        }):Ships.item(id);}
    }
    static final RegistryObject<net.minecraft.sounds.SoundEvent> SAIL_SOUND=ForgottenOcean.sound("sail_rustle");
    static final RegistryObject<net.minecraft.sounds.SoundEvent> CREAK=ForgottenOcean.sound("hull_creak");
    static void init(){
        Rig.values();
        var bus=net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.addListener(FishingShip::restLogout);
        bus.addListener(ShipRespawn::onEntityJoin);
        bus.addListener(ShipRespawn::onEntityLeave);
        bus.addListener(ShipRespawn::onServerStopped);
        bus.addListener(ShipRespawn::onSetSpawn);
        bus.addListener(ShipRespawn::onRespawn);
    }
    static Component msg(String key,Object... args){return Component.translatable("ship.rivercraft."+key,args);}
    static void oceanRequired(Player player){
        if(player instanceof ServerPlayer server)server.displayClientMessage(msg("ocean_only"),true);
    }
    static FishingShip launch(ServerPlayer p,BlockPos origin){
        var level=p.serverLevel();
        if(!OceanMaterials.ocean(level)){oceanRequired(p);return null;}
        for(BlockPos column:BlockPos.spiralAround(origin,4,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)){
            for(int dy=1;dy>=-2;dy--){
                var pos=column.offset(0,dy,0);
                if(!level.hasChunkAt(pos)||!level.mayInteract(p,pos)||!level.getWorldBorder().isWithinBounds(pos)||!level.getFluidState(pos).is(FluidTags.WATER)||!level.getBlockState(pos.above()).isAir()) continue;
                var ship=TYPE.get().create(level);
                ship.setYRot(p.getYRot());
                ship.prepareLaunch(pos.getX()+.5,pos.getY()+level.getFluidState(pos).getHeight(level,pos),pos.getZ()+.5);
                if(ShipCollision.hullOccupied(ship,ship.getBoundingBox(),null)
                    || !ShipCollision.terrainClear(ship,ship.deckPose())
                    || !level.getEntities(ship,ship.getBoundingBox(),e->!(e instanceof FishingShip)
                        && !e.isSpectator() && ShipCollision.withinHull(ship,e.getBoundingBox())).isEmpty()) continue;
                ship.owner=p.getUUID();
                if(level.addFreshEntity(ship)){CampaignEvents.shipLaunched(p,ship);return ship;}
            }
        }
        p.displayClientMessage(msg("need_water"),true);
        return null;
    }
    static void open(ServerPlayer player,FishingShip ship,BlockPos dock){
        open(player,ship,dock,false);
    }
    static void open(ServerPlayer player,FishingShip ship,BlockPos dock,boolean packAllowed){
        open(player,ship,dock,packAllowed,-1);
    }
    static void open(ServerPlayer player,FishingShip ship,BlockPos dock,boolean packAllowed,int chest){
        if(ship!=null && !ship.canManage(player)) return;
        NetworkHooks.openScreen(player,new SimpleMenuProvider((id,inv,p)->new ShipMenu(id,inv,ship,dock,packAllowed,chest),
            msg(chest>=0?"hold_title":dock==null?"rack_title":"yard")),buf->{
            buf.writeInt(ship==null?-1:ship.getId());
            buf.writeBoolean(dock!=null);
            if(dock!=null)buf.writeBlockPos(dock);
            buf.writeBoolean(packAllowed);
            buf.writeByte(chest);
            buf.writeByte(ship==null?0:ship.cargo());
        });
    }
    static void openCabin(ServerPlayer player,FishingShip ship,ShipCabinMenu.Page page) {
        if (!ShipCabinMenu.access(player,ship,page)) {
            player.displayClientMessage(msg("cabin_unavailable"),true);
            return;
        }
        var lines = ShipSurvey.lines(player,ship,page);
        var landing = page == ShipCabinMenu.Page.CHART ? ShipCabinMenu.verifiedLanding(player) : null;
        if (page == ShipCabinMenu.Page.CHART) ship.surveyChart();
        NetworkHooks.openScreen(player,new SimpleMenuProvider((id,inv,p)->new ShipCabinMenu(id,inv,ship,page,lines),
            msg("cabin_" + page.key())),buf->{
                buf.writeInt(ship.getId());
                buf.writeEnum(page);
                buf.writeCollection(lines,(b,line)->b.writeComponent(line));
                if (page == ShipCabinMenu.Page.CHART) {
                    ship.chart.encode(buf);
                    buf.writeCollection(ship.log.labels(),(b,label)->b.writeUtf(label,32));
                    buf.writeBoolean(landing != null);
                    if (landing != null) buf.writeBlockPos(landing);
                }
            });
    }
    static void openWorkbench(ServerPlayer player,FishingShip ship) {
        var access=net.minecraft.world.inventory.ContainerLevelAccess.create(ship.level(),ship.blockPosition());
        if (!workbenchAvailable(player,ship)) {
            player.displayClientMessage(msg("cabin_unavailable"),true);
            return;
        }
        player.openMenu(new SimpleMenuProvider((id,inventory,viewer)->new net.minecraft.world.inventory.CraftingMenu(id,inventory,access) {
            @Override public boolean stillValid(Player candidate) { return workbenchAvailable(candidate,ship); }
        },msg("cabin_workbench")));
    }

    private static boolean workbenchAvailable(Player player,FishingShip ship) {
        if (!player.isAlive() || player.isSpectator() || player.level()!=ship.level() || !ship.isAlive()
            || !OceanMaterials.ocean(player.level()) || ship.tier()<2 || !ship.canManage(player)) return false;
        var box=ShipDeck.plan(ship.tier()).stations().get(ShipDeck.Station.WORKBENCH.ordinal());
        return player.distanceToSqr(ship.deckPose().world(box.getCenter())) <= 36;
    }
    static final class Yard extends Block {
        private static final net.minecraft.world.phys.shapes.VoxelShape SHAPE =
            net.minecraft.world.phys.shapes.Shapes.or(
                Block.box(0,0,0,16,12,16), Block.box(1,12,2,9,12.4,10),
                Block.box(11,12,1,14,15,4), Block.box(1,12,13,15,14,15));

        Yard(){super(Properties.copy(Blocks.SMITHING_TABLE).noOcclusion());}

        @Override
        public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context){
            return SHAPE;
        }
        @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
            if(!OceanMaterials.ocean(level)){oceanRequired(p);return InteractionResult.FAIL;}
            if(p instanceof ServerPlayer sp){
                var berth=new net.minecraft.world.phys.AABB(pos).inflate(6,5,6);
                var ships=level.getEntitiesOfClass(FishingShip.class,ShipCollision.search(berth,0),
                    s->s.canManage(p) && s.getBoundingBox().intersects(berth));
                open(sp,ships.stream().min(Comparator.comparingDouble(s->s.distanceToSqr(p))).orElse(null),pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}

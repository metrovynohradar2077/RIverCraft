package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class ShipCabinMenu extends AbstractContainerMenu {
    enum Page {
        GALLEY, CHART, JOURNAL, REPAIR, SONAR, WELL, CABINET;
        String key() { return name().toLowerCase(java.util.Locale.ROOT); }
        boolean available(FishingShip ship) {
            return switch (this) {
                case GALLEY, JOURNAL -> ship.tier() >= 3;
                case CHART, REPAIR, CABINET -> ship.tier() >= 2;
                case SONAR -> ship.has(Ships.Rig.SONAR);
                case WELL -> ship.has(Ships.Rig.WELL);
            };
        }
    }

    static final int DEPTH=0, PROGRESS=1, FIRE=2, SELECTED=3, POINT_COUNT=4,
        AUTO_WELL=5, MEAL=6, POINT_START=8;
    static final int MARK=1, START=2, FORGET=3, BIND=4, REPAIR=5, FLAG=6, AUTO=7, POINT=16, SORT=32;
    private static final int DATA_SIZE = POINT_START+ShipLog.MAX_POINTS*4;
    final FishingShip ship;
    final Page page;
    final List<Component> report;
    final Inventory inventory;
    final ShipChart chart = new ShipChart();
    BlockPos landing;
    List<String> labels=List.of();
    private final ContainerData data;
    private final int vesselSlots;
    private long nextSurvey = Long.MIN_VALUE;

    ShipCabinMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id,inv,find(inv,buf.readInt()),buf.readEnum(Page.class),buf.readList(FriendlyByteBuf::readComponent));
        if (page == Page.CHART) {
            chart.decode(buf);
            labels = buf.readList(b->b.readUtf(32));
            landing = buf.readBoolean() ? buf.readBlockPos() : null;
        }
    }

    private static FishingShip find(Inventory inv,int entity) {
        return inv.player.level().getEntity(entity) instanceof FishingShip ship ? ship : null;
    }

    ShipCabinMenu(int id,Inventory inv,FishingShip ship,Page page,List<Component> report) {
        super(Ships.CABIN.get(),id);
        this.inventory = inv;
        this.ship = ship;
        this.page = page;
        this.report = report;
        data = new SimpleContainerData(DATA_SIZE);
        if (page == Page.GALLEY) {
            var galley = ship != null && !inv.player.level().isClientSide ? ship.galley : new SimpleContainer(ShipGalley.SIZE);
            for (int i = 0; i < ShipGalley.INGREDIENTS; i++) addSlot(new Slot(galley,i,22+i*22,69));
            addSlot(new Slot(galley,ShipGalley.FUEL,22,94) {
                @Override public boolean mayPlace(ItemStack item) { return ShipGalley.fuel(item) > 0; }
            });
            addSlot(new Slot(galley,ShipGalley.RESULT,199,69) {
                @Override public boolean mayPlace(ItemStack item) { return false; }
            });
        }
        if (page == Page.WELL) {
            var hold = ship != null && !inv.player.level().isClientSide ? ship.hold : new SimpleContainer(FishingShip.SIZE);
            for (int i = 0; i < 9; i++) addSlot(new Slot(hold,FishingShip.WELL+i,32+i*18,66) {
                @Override public boolean mayPlace(ItemStack item) { return item.is(ShipMenu.FISH); }
            });
        }
        if (page == Page.CABINET) {
            var cab = ship != null && !inv.player.level().isClientSide ? ship.cabinet : new SimpleContainer(FishingShip.CABINET_SIZE);
            for (int i = 0; i < FishingShip.CABINET_SIZE; i++) addSlot(new Slot(cab,i,36+i*18,66));
            if (ship != null && !inv.player.level().isClientSide) ship.cabinetViewer(1);
        }
        vesselSlots = slots.size();
        if (vesselSlots > 0) {
            for (int i = 0; i < 27; i++) addSlot(new Slot(inv,9+i,36+i%9*18,130+i/9*18));
            for (int i = 0; i < 9; i++) addSlot(new Slot(inv,i,36+i*18,188));
        }
        addDataSlots(data);
        if (!inv.player.level().isClientSide) updateData();
    }

    static boolean access(Player player,FishingShip ship,Page page) {
        return ship != null && player.isAlive() && !player.isSpectator() && ship.isAlive()
            && player.level() == ship.level() && OceanMaterials.ocean(player.level())
            && page.available(ship) && (player.level().isClientSide || ship.canManage(player))
            && ship.nearHull(player.position(),ShipPacking.REACH);
    }

    @Override public boolean stillValid(Player player) { return access(player,ship,page); }

    @Override public void removed(Player player) {
        super.removed(player);
        if (page == Page.CABINET && ship != null && !player.level().isClientSide) ship.cabinetViewer(-1);
    }

    @Override public void broadcastChanges() {
        if (!inventory.player.level().isClientSide) updateData();
        super.broadcastChanges();
    }

    private void updateData() {
        if (ship == null) return;
        long now = inventory.player.level().getGameTime();
        if ((page == Page.CHART || page == Page.SONAR) && now >= nextSurvey) {
            data.set(DEPTH,ShipSurvey.depth(ship));
            nextSurvey = now+10;
        }
        if (page == Page.GALLEY) {
            data.set(PROGRESS,ship.galley.progress());
            data.set(FIRE,ship.galley.burning() ? 1 : 0);
            putCoordinate(MEAL,net.minecraft.world.item.Item.getId(ship.galley.target().getItem()));
        }
        if (page == Page.WELL) data.set(AUTO_WELL,ship.autoWell ? 1 : 0);
        if (page == Page.CHART) {
            var points = ship.log.points();
            var currentLabels = ship.log.labels();
            if (!currentLabels.equals(labels)) {
                labels = currentLabels;
                if (inventory.player instanceof ServerPlayer player && player.connection != null && player.containerMenu == this)
                    FishingNetwork.chartLabels(player,containerId,labels);
            }
            data.set(SELECTED,ship.log.selected);
            data.set(POINT_COUNT,points.size());
            for (int i = 0; i < points.size(); i++) {
                putCoordinate(POINT_START+i*4,points.get(i).getX());
                putCoordinate(POINT_START+i*4+2,points.get(i).getZ());
            }
        }
    }

    private void putCoordinate(int index,int value) {
        data.set(index,(short)value);
        data.set(index+1,(short)(value>>16));
    }

    private int coordinate(int index) { return data.get(index)&65535 | data.get(index+1)<<16; }
    BlockPos point(int i) { return new BlockPos(coordinate(POINT_START+i*4),0,coordinate(POINT_START+i*4+2)); }
    int stat(int i) { return data.get(i); }
    ItemStack meal() { return new ItemStack(net.minecraft.world.item.Item.byId(coordinate(MEAL))); }
    String label(int index) { return index >= 0 && index < labels.size() ? labels.get(index) : ""; }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (stillValid(player)) super.clicked(index,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (index < vesselSlots) moved = moveItemStackTo(stack,vesselSlots,slots.size(),true);
        else if (page == Page.CABINET) moved = moveItemStackTo(stack,0,vesselSlots,false);
        else if (page == Page.WELL) moved = stack.is(ShipMenu.FISH) && moveItemStackTo(stack,0,vesselSlots,false);
        else if (page == Page.GALLEY && ShipGalley.fuel(stack) > 0)
            moved = moveItemStackTo(stack,ShipGalley.FUEL,ShipGalley.FUEL+1,false);
        else moved = page == Page.GALLEY && moveItemStackTo(stack,0,ShipGalley.INGREDIENTS,false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (!(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        return switch (page) {
            case REPAIR -> id == REPAIR && ship.repair(server);
            case CHART -> navigate(server,id);
            case WELL -> {
                if (id == AUTO) {
                    ship.autoWell = !ship.autoWell;
                    yield true;
                }
                yield id >= SORT && id < SORT+3 && sort(id-SORT);
            }
            case JOURNAL, GALLEY, SONAR, CABINET -> false;
        };
    }

    void renamePoint(ServerPlayer player,int index,String text) {
        if (page == Page.CHART && stillValid(player)) ship.log.rename(index,text);
    }

    private boolean navigate(ServerPlayer player,int id) {
        var log = ship.log;
        if (id >= POINT && id < POINT+ShipLog.MAX_POINTS) return log.choose(id-POINT);
        switch (id) {
            case MARK, START -> {
                var pos = id == MARK ? ship.blockPosition() : verifiedLanding(player);
                if (pos == null) {
                    player.displayClientMessage(Ships.msg("chart_no_landing"),true);
                    return false;
                }
                if (log.mark(new BlockPos(pos.getX(),0,pos.getZ()))) return true;
                player.displayClientMessage(Ships.msg("chart_full"),true);
            }
            case FORGET -> { return log.forget(); }
            case BIND -> {
                var destination = log.destination();
                var compass = player.getInventory().items.stream().filter(s->s.is(Ships.COMPASS.get())).findFirst().orElse(ItemStack.EMPTY);
                if (destination != null && !compass.isEmpty()) {
                    ShipCompass.bind(compass,destination);
                    player.getInventory().setChanged();
                    player.displayClientMessage(Ships.msg("compass_target",destination.getX(),destination.getZ()),true);
                    return true;
                }
                player.displayClientMessage(Ships.msg("chart_need_compass"),true);
            }
            case FLAG -> {
                ship.getEntityData().set(FishingShip.FLAG,ShipFlags.next(ship.getEntityData().get(FishingShip.FLAG)));
                return true;
            }
            default -> { }
        }
        return false;
    }

    static BlockPos verifiedLanding(ServerPlayer player) {
        var memory = player.getPersistentData();
        if (memory.contains("rc_ocean_landing",4)) return BlockPos.of(memory.getLong("rc_ocean_landing"));
        var sea = player.serverLevel();
        var column = new BlockPos(OceanLayout.START_LANDING[0],sea.getSeaLevel(),OceanLayout.START_LANDING[1]);
        if (sea.getChunkSource().getChunkNow(column.getX()>>4,column.getZ()>>4) == null) return null;
        var floor = sea.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column).below();
        var state = sea.getBlockState(floor);
        return floor.getY() >= OceanLayout.WATER_TOP+1 && state.getFluidState().isEmpty()
            && state.isFaceSturdy(sea,floor,net.minecraft.core.Direction.UP) ? column : null;
    }

    private boolean sort(int order) {
        var fish = new ArrayList<ItemStack>();
        for (int i = FishingShip.WELL; i < FishingShip.ART; i++) {
            var item = ship.hold.getItem(i);
            if (!item.isEmpty()) fish.add(item);
        }
        Comparator<ItemStack> species = Comparator.comparing(ItemStack::getDescriptionId);
        var comparator = switch (order) {
            case 1 -> Comparator.comparingDouble(ShipLog::weight).reversed().thenComparing(species);
            case 2 -> Comparator.<ItemStack>comparingInt(item->item.getRarity().ordinal()).reversed().thenComparing(species);
            default -> species;
        };
        fish.sort(comparator);
        for (int i = 0; i < FishingShip.ART-FishingShip.WELL; i++)
            ship.hold.setItem(FishingShip.WELL+i,i < fish.size() ? fish.get(i) : ItemStack.EMPTY);
        return true;
    }
}

package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

public final class ShipMenu extends AbstractContainerMenu {
    static final int AUTO_WELL=5, OPEN_WELL=6, OPEN_SONAR=7;
    static final TagKey<Item> FISH=TagKey.create(Registries.ITEM,ForgottenOcean.id("whole_fish"));
    final FishingShip ship;
    final BlockPos dock;
    final Inventory inventory;
    final int boundary;
    final boolean packAllowed;
    enum View { HOLD, RACK, YARD }
    final View view;
    final int inventoryY;
    private final int chest;
    private final net.minecraft.world.inventory.DataSlot automatic=net.minecraft.world.inventory.DataSlot.standalone();
    ShipMenu(int id,Inventory inv,FriendlyByteBuf buf){
        this(id,inv,find(inv,buf.readInt()),buf.readBoolean()?buf.readBlockPos():null,buf.readBoolean(),buf.readByte(),buf.readUnsignedByte());
    }
    private static FishingShip find(Inventory inv,int id){return inv.player.level().getEntity(id) instanceof FishingShip s?s:null;}
    ShipMenu(int id,Inventory inv,FishingShip ship,BlockPos dock){
        this(id,inv,ship,dock,false);
    }
    ShipMenu(int id,Inventory inv,FishingShip ship,BlockPos dock,boolean packAllowed){
        this(id,inv,ship,dock,packAllowed,-1);
    }
    ShipMenu(int id,Inventory inv,FishingShip ship,BlockPos dock,boolean packAllowed,int chest){
        this(id,inv,ship,dock,packAllowed,chest,ship==null?0:ship.cargo());
    }
    private ShipMenu(int id,Inventory inv,FishingShip ship,BlockPos dock,boolean packAllowed,int chest,int cargo){
        super(Ships.MENU.get(),id);
        this.chest=chest;
        view=chest>=0?View.HOLD:dock==null?View.RACK:View.YARD;
        this.packAllowed=packAllowed && view!=View.HOLD;this.ship=ship;this.dock=dock;inventory=inv;
        inventoryY=view==View.HOLD?48+cargo/9*18:154;
        if(ship!=null){
            ship.chestViewer(chest,1);
            if(view!=View.RACK)for(int i=0;i<(view==View.HOLD?cargo:54);i++)shipSlot(i,8+i%9*18,33+i/9*18);
            if(view!=View.HOLD){
                int x=view==View.RACK?8:180;
                for(int i=0;i<7;i++)shipSlot(54+i,x+i%4*18,33+i/4*18);
                for(int i=0;i<9;i++)shipSlot(61+i,x+i%5*18,(view==View.RACK?83:75)+i/5*18);
                int art=view==View.RACK?98:258;
                int frames=view==View.RACK?16:2;
                for(int i=0;i<frames;i++)shipSlot(FishingShip.artSlot(i),art+i%4*18,33+i/4*18);
                shipSlot(FishingShip.SOCKET,art,view==View.RACK?119:54);
            }
        }
        boundary=slots.size();
        for(int i=0;i<27;i++)addSlot(new Slot(inv,9+i,8+i%9*18,inventoryY+i/9*18));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,8+i*18,inventoryY+57));
        addDataSlot(automatic);
        if(!inv.player.level().isClientSide && ship!=null)automatic.set(ship.autoWell?1:0);
    }

    boolean automaticWell(){return automatic.get()!=0;}
    Slot holdSlot(int index){
        for(int i=0;i<boundary;i++)if(slots.get(i).getContainerSlot()==index)return slots.get(i);
        throw new IllegalArgumentException("No hold slot "+index+" in "+view);
    }
    int freeCargo(){
        int count=0;
        for(int i=0;i<boundary;i++)if(slots.get(i).getContainerSlot()<ship.cargo() && !slots.get(i).hasItem())count++;
        return count;
    }
    record WellStats(int slots,int fish,double weight){}
    static WellStats wellStats(List<Slot> slots,int start){
        int used=0,count=0;
        double weight=0;
        for(int i=start;i<start+9;i++){
            var fish=slots.get(i).getItem();
            if(fish.isEmpty())continue;
            used++;
            count+=fish.getCount();
            weight+=ShipLog.weight(fish)*fish.getCount();
        }
        return new WellStats(used,count,weight);
    }
    WellStats wellStats(){return wellStats(slots,view==View.RACK?7:61);}
    @Override public void broadcastChanges(){
        if(!inventory.player.level().isClientSide && ship!=null)automatic.set(ship.autoWell?1:0);
        super.broadcastChanges();
    }
    @Override public void removed(Player player) {
        super.removed(player);
        if (ship != null) ship.chestViewer(chest,-1);
    }
    private void shipSlot(int i,int x,int y){
        addSlot(new Slot(ship.hold,i,x,y){
            public boolean isActive(){
                if(!OceanMaterials.ocean(inventory.player.level()))return false;
                if(i<54)return i<ship.cargo();
                if(i<61)return i-54<ship.rigs();
                if(i<70)return ship.has(Ships.Rig.WELL);
                if(i==FishingShip.SOCKET)return ship.has(Ships.Rig.CHARM);
                return ship.tier()>=3;
            }
            public int getMaxStackSize(){return (i>=54 && i<61)||i>=70?1:64;}
            public boolean mayPickup(Player p){
                if(!isActive())return false;
                if(i>=54 && i<61 && getItem().is(Ships.Rig.CHARM.item.get()) && !ship.hold.getItem(FishingShip.SOCKET).isEmpty())return false;
                if(i>=54 && i<61 && getItem().is(Ships.Rig.WELL.item.get()))
                    for(int j=61;j<70;j++)if(!ship.hold.getItem(j).isEmpty())return false;
                return true;
            }
            public boolean mayPlace(ItemStack stack){
                if(!isActive())return false;
                if(i<54)return true;
                if(i==FishingShip.SOCKET)return FishingShip.shipRelic(stack)>0;
                if(i>=70)return FishingShip.portrait(stack)>=0;
                if(i>=61)return stack.is(FISH);
                for(var rig:Ships.Rig.values())if(stack.is(rig.item.get()))return !ship.has(rig)||getItem().is(stack.getItem());
                return false;
            }
        });
    }
    public boolean stillValid(Player p){
        if(!p.isAlive())return false;
        if(!OceanMaterials.ocean(p.level()) && (!packAllowed || dock!=null || ship==null
            || (!p.level().isClientSide && !ship.isOwnedBy(p))))return false;
        if(dock!=null && (!p.level().getBlockState(dock).is(Ships.YARD.get()) || p.distanceToSqr(dock.getX()+.5,dock.getY()+.5,dock.getZ()+.5)>64))return false;
        return ship==null?dock!=null:ship.isAlive() && ship.level()==p.level() && (p.level().isClientSide||ship.canManage(p))
            && (dock==null?ship.nearHull(p.position(),ShipPacking.REACH)
                :ship.getBoundingBox().inflate(6,5,6).contains(net.minecraft.world.phys.Vec3.atCenterOf(dock)));
    }
    public void clicked(int index,int button,ClickType type,Player player){
        if(OceanMaterials.ocean(player.level()) && stillValid(player) && (index<0 || index<slots.size() && slots.get(index).isActive()))super.clicked(index,button,type,player);
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.isActive()&&super.canTakeItemForPickAll(stack,slot);}
    public ItemStack quickMoveStack(Player p,int index){
        if(!OceanMaterials.ocean(p.level())||!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
        var stack=slot.getItem();var copy=stack.copy();
        if(index<boundary){if(!moveItemStackTo(stack,boundary,slots.size(),true))return ItemStack.EMPTY;}
        else if(ship==null || !(view==View.RACK ? moveEquipment(stack)
            : moveItemStackTo(stack,0,Math.min(ship.cargo(),boundary),false)))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,stack);return copy;
    }
    private boolean moveEquipment(ItemStack stack){
        // The displayed module, saddle tank, portrait and amulet slots enforce the same
        // filters and limits as the yard. Inactive slots never receive items.
        for(int i=0;i<boundary;i++){
            var slot=slots.get(i);
            if(slot.isActive() && slot.mayPlace(stack) && moveItemStackTo(stack,i,i+1,false))return true;
        }
        return false;
    }
    record Cost(Item item,int count){}
    List<Cost> cost(){
        if(ship==null)return List.of(new Cost(OceanMaterials.PLANKS.get().asItem(),5),new Cost(OceanMaterials.FIBER.get(),2));
        if(ship.tier()>=4)return List.of();
        if(ship.tier()==3)return List.of(new Cost(OceanMaterials.LEVIATHAN_BONE.get(),4),
            new Cost(OceanMaterials.PLANKS.get().asItem(),48),new Cost(OceanMaterials.INGOT.get(),20),
            new Cost(OceanMaterials.FIBER.get(),16),new Cost(OceanMaterials.PEARL.get(),6),
            new Cost(OceanMaterials.DROWNED_GOLD.get(),12),new Cost(OceanMaterials.SIREN_SILK.get(),8),
            new Cost(OceanMaterials.STORM_SALT.get(),12),new Cost(OceanMaterials.HEART.get(),1));
        boolean cutter=ship.tier()==1;
        if(cutter)return List.of(new Cost(Ships.CUTTER_PLAN.get(),1),new Cost(OceanMaterials.INGOT.get(),6),
            new Cost(OceanMaterials.FIBER.get(),8),new Cost(ForgottenOcean.LUNAR_CARP.get(),1));
        return List.of(new Cost(Ships.ABYSS_PLAN.get(),1),new Cost(OceanMaterials.INGOT.get(),12),
            new Cost(OceanMaterials.SHARD.get(),8),new Cost(OceanMaterials.PEARL.get(),3),
            new Cost(OceanMaterials.HEART.get(),1),new Cost(OceanMaterials.SCALE.get(),2));
    }
    boolean afford(List<Cost> costs){return inventory.player.isCreative()||costs.stream().allMatch(c->inventory.items.stream().filter(s->s.is(c.item)).mapToInt(ItemStack::getCount).sum()>=c.count);}
    void pay(List<Cost> costs){
        if(inventory.player.isCreative())return;
        for(var c:costs){int left=c.count;for(var s:inventory.items)if(s.is(c.item)){int n=Math.min(left,s.getCount());s.shrink(n);left-=n;if(left==0)break;}}
        inventory.setChanged();
    }
    public boolean clickMenuButton(Player player,int action){
        if(!(player instanceof ServerPlayer sp))return false;
        if(action==4)return packAllowed?ShipPacking.pack(sp,ship):ShipPacking.reject(sp,"pack_owner");
        if(!stillValid(player)||view==View.HOLD)return false;
        if(!OceanMaterials.ocean(player.level()))return false;
        if(ship!=null && (action==AUTO_WELL || action==OPEN_WELL || action==OPEN_SONAR)){
            var page=action==OPEN_SONAR?ShipCabinMenu.Page.SONAR:ShipCabinMenu.Page.WELL;
            if(!page.available(ship)){
                sp.displayClientMessage(Ships.msg(action==OPEN_SONAR?"sonar_install":"well_install"),true);
                return false;
            }
            if(action==AUTO_WELL){ship.autoWell=!ship.autoWell;return true;}
            Ships.openCabin(sp,ship,page);
            return true;
        }
        if(action==1 && ship!=null && ship.hasAnchor()){ship.toggleAnchor();return true;}
        if(dock==null)return false;
        if(action==0){
            if(ship!=null&&ship.tier()==3&&!player.isCreative()&&!CampaignEvents.hasVictory(sp)){
                sp.displayClientMessage(Component.translatable("campaign.rivercraft.message.need_victory"),true);return false;
            }
            var costs=cost();if(costs.isEmpty()||!afford(costs)){sp.displayClientMessage(Ships.msg("materials"),true);return false;}
            if(ship==null){
                var built=Ships.launch(sp,dock);
                if(built==null)return false;
                pay(costs);sp.closeContainer();sp.displayClientMessage(Ships.msg("launched"),true);
            }else{
                if(!ship.upgradeFits()){sp.displayClientMessage(Ships.msg("need_water"),true);return false;}
                ship.upgrade();pay(costs);
            }
            return true;
        }
        if(ship==null)return false;
        if(action==2)return ship.repair(sp);
        if(action==3 && ship.tier()>1){
            for(var s:inventory.items)if(s.getItem() instanceof DyeItem dye){
                ship.dyeSail(dye.getDyeColor());if(!sp.isCreative())s.shrink(1);inventory.setChanged();return true;
            }
            sp.displayClientMessage(Ships.msg("need_dye"),true);
        }
        return false;
    }
}

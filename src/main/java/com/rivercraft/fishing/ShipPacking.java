package com.rivercraft.fishing;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** The carried item is a one-use key; the authoritative cargo stays in the world save. */
final class ShipPacking extends SavedData {
    static final String KEY = "PackedShip";
    static final double REACH = 6;
    private final CompoundTag ships;

    private ShipPacking(CompoundTag ships) { this.ships = ships; }

    static ShipPacking get(ServerPlayer player){
        return player.serverLevel().getServer().overworld().getDataStorage().computeIfAbsent(
            tag->new ShipPacking(tag.getCompound("Ships")),()->new ShipPacking(new CompoundTag()),"rivercraft_packed_ships");
    }

    @Override public CompoundTag save(CompoundTag tag){
        tag.put("Ships",ships.copy());
        return tag;
    }

    CompoundTag take(UUID id){
        String key=id.toString();
        if(!ships.contains(key,10))return null;
        CompoundTag data=ships.getCompound(key);
        ships.remove(key);
        setDirty();
        return data;
    }

    void put(UUID id,CompoundTag data){
        ships.put(id.toString(),data);
        setDirty();
    }

    static String problem(ServerPlayer player,FishingShip ship){
        if(ship==null || !ship.isAlive() || ship.level()!=player.level() || !player.isAlive())return "pack_unavailable";
        if(player.isSpectator() || !ship.isOwnedBy(player))return "pack_owner";
        if(!ship.nearHull(player.position(),REACH))return "pack_reach";
        if(ship.getPassengers().stream().anyMatch(ship::isResting))return "pack_berth";
        if(ship.isVehicle())return "pack_passengers";
        if(ship.hasOtherDeckPlayers(player))return "pack_deck";
        if(!ship.stopped())return "pack_stop";
        if(FishingSessions.blocksPacking(player,ship))return "pack_fishing";
        return null;
    }

    static boolean reject(ServerPlayer player,String problem){
        player.displayClientMessage(Ships.msg(problem),true);
        return false;
    }

    static boolean pack(ServerPlayer player,FishingShip ship){
        String problem=problem(player,ship);
        if(problem!=null)return reject(player,problem);
        // Closing first returns the carried menu stack before we reserve a free slot.
        player.closeContainer();
        int slot=player.getInventory().getFreeSlot();
        if(slot<0)return reject(player,"pack_space");
        var stack=new ItemStack(Ships.kit(ship.tier()));
        if(ship.hasCustomName())stack.setHoverName(ship.getCustomName());
        UUID key=UUID.randomUUID();
        var tag=stack.getOrCreateTag();
        tag.putUUID(KEY,key);
        int occupied=0;
        for(int i=0;i<ship.cargo();i++)if(!ship.hold.getItem(i).isEmpty())occupied++;
        tag.putInt("CargoUsed",occupied);
        var data=new CompoundTag();
        ship.addAdditionalSaveData(data);
        if(ship.hasCustomName())data.putString("CustomName",net.minecraft.network.chat.Component.Serializer.toJson(ship.getCustomName()));
        get(player).put(key,data);
        ShipRespawn.unregister(ship);
        ship.discard();
        player.getInventory().setItem(slot,stack);
        return true;
    }
}

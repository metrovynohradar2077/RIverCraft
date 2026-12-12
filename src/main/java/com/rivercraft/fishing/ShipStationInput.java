package com.rivercraft.fishing;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=RiverCraft.ID,value=Dist.CLIENT)
public final class ShipStationInput {
    private ShipStationInput(){}

    static void hint(net.minecraftforge.client.gui.overlay.ForgeGui gui,net.minecraft.client.gui.GuiGraphics graphics,
                     float partial,int width,int height){
        var client=Minecraft.getInstance();
        if(client.player==null || client.screen!=null || client.options.hideGui)return;
        var target=ShipStations.aim(client.player);
        if(target==null)return;
        String key=client.player.isShiftKeyDown()?"station_hint_menu":switch(target.station()){
            case HELM->"station_hint_helm";
            case BENCH,SEAT_2,SEAT_3,SEAT_4,SEAT_5->"station_hint_bench";
            case MESS_SEAT_1,MESS_SEAT_2,MESS_SEAT_3,MESS_SEAT_4->"station_hint_mess_seat";
            case HOLD,CABIN_CHEST->"station_hint_hold";
            case RACK->"station_hint_rack";
            case BOARD_PORT,BOARD_STARBOARD->"station_hint_board";
            case BED,BED_2,BED_3,BED_4 -> "station_hint_bed";
            case HATCH -> "station_hint_hatch";
            case CROWS_NEST -> "station_hint_crows_nest";
            case WORKBENCH -> "station_hint_workbench";
            case GALLEY,CHART,JOURNAL,REPAIR,SONAR,WELL,CABINET,CABINET_2 -> "station_hint_" + target.station().page().key();
        };
        graphics.drawCenteredString(client.font,Ships.msg(key),width/2,height/2+13,0xe5d0a6);
    }

    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered event){
        if(!event.isUseItem())return;
        var client = Minecraft.getInstance();
        var player=client.player;
        if(player==null || client.screen!=null || !client.isWindowActive())return;
        if(player.getItemInHand(event.getHand()).getItem() instanceof ShipKit){
            sendSelectedSlot(player);
            FishingNetwork.launchShip(event.getHand(),ShipKit.target(player),player.getYRot());
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if(event.getHand()!=InteractionHand.MAIN_HAND)return;
        var target=ShipStations.aim(player);
        if(target==null)return;
        sendSelectedSlot(player);
        FishingNetwork.shipStation(target);
        event.setSwingHand(true);
        event.setCanceled(true);
    }

    private static void sendSelectedSlot(net.minecraft.client.player.LocalPlayer player){
        // Cancelled use events do not go through MultiPlayerGameMode's normal slot sync.
        player.connection.send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(player.getInventory().selected));
    }
}

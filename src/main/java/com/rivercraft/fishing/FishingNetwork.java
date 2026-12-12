package com.rivercraft.fishing;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class FishingNetwork {
    private static final String VERSION = "7.4.13";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(RiverCraft.ID, "fishing_hud"), () -> VERSION, VERSION::equals, VERSION::equals);
    public static final int CLEAR=0, WAIT=1, BITE=2, FIGHT=3, CAST=4, NOTICE=5, CAUGHT=6;
    public record State(int stage, Component label, ItemStack icon, float target, float cursor, float zone,
                        float progress, float tension, float stamina, float distance, int drag, float bite,
                        boolean surge, float targetVelocity, float cursorVelocity, boolean aligned,
                        int skillId,int skillAge,int skillDuration,int skillStart,int skillWidth,int skillResult) {
        public static State notice(int stage, Component label, ItemStack icon) {
            return new State(stage,label,icon,0,0,0,0,0,0,0,0,0,false,0,0,false,0,0,0,0,0,0);
        }
    }
    public record Input(boolean reel, boolean adjustDrag) {}
    public record TreasureResult(ItemStack reward) {}
    public record SkillPress(int id) {}
    public record CampaignAction(int action) {}
    public record CampaignState(String quest,int phase,int cooldown,boolean lamp,boolean victory,boolean rescue) {}
    record JournalState(CampaignJournal.Snapshot snapshot,boolean open) {}
    record JournalTracking(String quest,boolean enabled) {}
    record ShipName(int menu,String name){}
    record PointName(int menu,int point,String name){}
    record ChartLabels(int menu,java.util.List<String> labels){}
    record ShipStation(int ship,int station,net.minecraft.world.phys.Vec3 point){}
    static void shipStation(ShipStations.Target target){
        CHANNEL.sendToServer(new ShipStation(target.ship().getId(),target.station().ordinal(),target.point()));
    }
    record ShipLaunch(net.minecraft.world.InteractionHand hand,net.minecraft.core.BlockPos cell,double x,double z,float yaw){}
    static void launchShip(net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit,float yaw){
        CHANNEL.sendToServer(hit==null?new ShipLaunch(hand,null,0,0,yaw):
            new ShipLaunch(hand,hit.getBlockPos(),hit.getLocation().x,hit.getLocation().z,yaw));
    }
    static void rename(int menu,String name){CHANNEL.sendToServer(new ShipName(menu,name));}
    static void renamePoint(int menu,int point,String name){CHANNEL.sendToServer(new PointName(menu,point,name));}
    static void chartLabels(ServerPlayer player,int menu,java.util.List<String> labels) {
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new ChartLabels(menu,labels));
    }
    public static void init() {
        CHANNEL.registerMessage(9,CampaignAction.class,(m,b)->b.writeVarInt(m.action()),b->new CampaignAction(b.readVarInt()),(m,source)->{
            var ctx=source.get();ctx.enqueueWork(()->{if(ctx.getSender()!=null)CampaignEvents.action(ctx.getSender(),m.action());});ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(10,CampaignState.class,(m,b)->{b.writeUtf(m.quest());b.writeVarInt(m.phase());b.writeVarInt(m.cooldown());b.writeBoolean(m.lamp());b.writeBoolean(m.victory());b.writeBoolean(m.rescue());},
            b->new CampaignState(b.readUtf(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readBoolean(),b.readBoolean()),(m,source)->{
            var ctx=source.get();ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->CampaignClient.accept(m.quest(),m.phase(),m.cooldown(),m.lamp(),m.victory(),m.rescue())));ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(11,JournalState.class,(m,b)->{m.snapshot().write(b);b.writeBoolean(m.open());},
            b->new JournalState(CampaignJournal.Snapshot.read(b),b.readBoolean()),(m,source)->{
            var ctx=source.get();ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->CampaignClient.journal(m.snapshot(),m.open())));ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(12,JournalTracking.class,(m,b)->{b.writeUtf(m.quest(),4);b.writeBoolean(m.enabled());},
            b->new JournalTracking(b.readUtf(4),b.readBoolean()),(m,source)->{
            var ctx=source.get();
            ctx.enqueueWork(()->{
                var player=ctx.getSender();
                if(player!=null && CampaignJournal.track(CampaignWorldData.get(player.server),player,m.quest(),m.enabled()))
                    CampaignJournal.send(player,false);
            });
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(7,PointName.class,(m,b)->{
            b.writeVarInt(m.menu());b.writeByte(m.point());b.writeUtf(m.name(),32);
        },b->new PointName(b.readVarInt(),b.readByte(),b.readUtf(32)),(m,source)->{
            var ctx=source.get();
            ctx.enqueueWork(()->{
                var player=ctx.getSender();
                if(player!=null && player.containerMenu instanceof ShipCabinMenu menu && menu.containerId==m.menu())
                    menu.renamePoint(player,m.point(),m.name());
            });
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(8,ChartLabels.class,(m,b)->{
            b.writeVarInt(m.menu());b.writeCollection(m.labels(),(buf,label)->buf.writeUtf(label,32));
        },b->new ChartLabels(b.readVarInt(),b.readList(buf->buf.readUtf(32))),(m,source)->{
            var ctx=source.get();
            ctx.enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->ShipCabinScreen.acceptLabels(m)));
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(6,ShipLaunch.class,(m,b)->{
            b.writeEnum(m.hand());b.writeFloat(m.yaw());b.writeBoolean(m.cell()!=null);
            if(m.cell()!=null){b.writeBlockPos(m.cell());b.writeDouble(m.x());b.writeDouble(m.z());}
        },b->{
            var hand=b.readEnum(net.minecraft.world.InteractionHand.class);
            float yaw=b.readFloat();
            return b.readBoolean()?new ShipLaunch(hand,b.readBlockPos(),b.readDouble(),b.readDouble(),yaw):
                new ShipLaunch(hand,null,0,0,yaw);
        },(m,source)->{
            var ctx=source.get();
            ctx.enqueueWork(()->{
                var p=ctx.getSender();
                if(p==null)return;
                var stack=p.getItemInHand(m.hand());
                if(stack.getItem() instanceof ShipKit kit)kit.launchClick(p,stack,m.cell(),m.x(),m.z(),m.yaw());
            });
            ctx.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(5,ShipStation.class,(m,b)->{
            b.writeVarInt(m.ship());b.writeByte(m.station());
            b.writeDouble(m.point().x);b.writeDouble(m.point().y);b.writeDouble(m.point().z);
        },b->new ShipStation(b.readVarInt(),b.readUnsignedByte(),new net.minecraft.world.phys.Vec3(
            b.readDouble(),b.readDouble(),b.readDouble())),(m,source)->{
                var ctx=source.get();
                ctx.enqueueWork(()->{
                    var p=ctx.getSender();
                    if(p!=null)ShipStations.handle(p,m.ship(),m.station(),m.point());
                });
                ctx.setPacketHandled(true);
            },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(4,ShipName.class,(m,b)->{b.writeVarInt(m.menu());b.writeUtf(m.name(),32);},
            b->new ShipName(b.readVarInt(),b.readUtf(32)),(m,source)->{
                var ctx=source.get();
                ctx.enqueueWork(()->{
                    var p=ctx.getSender();
                    if(p!=null && p.containerMenu instanceof ShipMenu menu && menu.containerId==m.menu()
                        && menu.ship!=null && menu.dock!=null && menu.stillValid(p)){
                        String name=net.minecraft.SharedConstants.filterText(m.name()).strip();
                        menu.ship.setCustomName(name.isEmpty()?null:Component.literal(name));
                    }
                });
                ctx.setPacketHandled(true);
            },Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(0, State.class, FishingNetwork::encode, FishingNetwork::decode,
            FishingNetwork::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Input.class,
            (input, buf) -> { buf.writeBoolean(input.reel()); buf.writeBoolean(input.adjustDrag()); },
            buf -> new Input(buf.readBoolean(), buf.readBoolean()),
            FishingNetwork::handleInput, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, TreasureResult.class,
            (result, buf) -> buf.writeItem(result.reward()),
            buf -> new TreasureResult(buf.readItem()),
            FishingNetwork::handleTreasure, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3,SkillPress.class,(msg,buf)->buf.writeVarInt(msg.id()),
            buf->new SkillPress(buf.readVarInt()),FishingNetwork::handleSkill,Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }
    private static void encode(State s, FriendlyByteBuf b) {
        b.writeVarInt(s.stage()); b.writeComponent(s.label()); b.writeItem(s.icon()); b.writeFloat(s.target()); b.writeFloat(s.cursor());
        b.writeFloat(s.zone()); b.writeFloat(s.progress()); b.writeFloat(s.tension()); b.writeFloat(s.stamina());
        b.writeFloat(s.distance()); b.writeVarInt(s.drag()); b.writeFloat(s.bite()); b.writeBoolean(s.surge());
        b.writeFloat(s.targetVelocity()); b.writeFloat(s.cursorVelocity()); b.writeBoolean(s.aligned());
        b.writeVarInt(s.skillId()); b.writeVarInt(s.skillAge()); b.writeVarInt(s.skillDuration());
        b.writeVarInt(s.skillStart()); b.writeVarInt(s.skillWidth()); b.writeVarInt(s.skillResult());
    }
    private static State decode(FriendlyByteBuf b) {
        return new State(b.readVarInt(), b.readComponent(), b.readItem(), b.readFloat(), b.readFloat(), b.readFloat(),
            b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(), b.readFloat(), b.readBoolean(),
            b.readFloat(), b.readFloat(), b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readVarInt(),
            b.readVarInt(),b.readVarInt(),b.readVarInt());
    }
    private static void handle(State s, Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FishingHud.accept(s)));
        ctx.setPacketHandled(true);
    }
    private static void handleInput(Input input, Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) FishingSessions.input(sender, input.reel(), input.adjustDrag());
        });
        ctx.setPacketHandled(true);
    }
    private static void handleSkill(SkillPress msg,Supplier<NetworkEvent.Context> supplier) {
        var ctx=supplier.get(); ctx.enqueueWork(()->{ if(ctx.getSender()!=null) FishingSessions.skillPress(ctx.getSender(),msg.id()); });
        ctx.setPacketHandled(true);
    }
    public static void sendSkill(int id) { CHANNEL.sendToServer(new SkillPress(id)); }
    private static void handleTreasure(TreasureResult result, Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TreasureScreen.show(result.reward())));
        ctx.setPacketHandled(true);
    }
    public static void revealTreasure(ServerPlayer player, ItemStack reward) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TreasureResult(reward.copy()));
    }
    public static void sendInput(boolean reel, boolean adjustDrag) { CHANNEL.sendToServer(new Input(reel, adjustDrag)); }
    public static void send(ServerPlayer player, State state) { CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state); }
    public static void clear(ServerPlayer player) { send(player, State.notice(CLEAR, Component.empty(), ItemStack.EMPTY)); }
    public static void sendCampaignAction(int action){CHANNEL.sendToServer(new CampaignAction(action));}
    public static void sendCampaign(ServerPlayer player,String quest,int phase,int cooldown,boolean lamp,boolean victory,boolean rescue){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new CampaignState(quest,phase,cooldown,lamp,victory,rescue));
    }
    static void sendJournal(ServerPlayer player,CampaignJournal.Snapshot snapshot,boolean open){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->player),new JournalState(snapshot,open));
    }
    static void trackJournal(int quest,boolean enabled){CHANNEL.sendToServer(new JournalTracking(CampaignQuest.ORDER.get(quest),enabled));}
}

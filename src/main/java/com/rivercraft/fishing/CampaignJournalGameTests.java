package com.rivercraft.fishing;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class CampaignJournalGameTests {
    @GameTest(template="tidal_pool")
    public static void journalReadOnlyAndPersistent(GameTestHelper test){
        var level=test.getLevel();
        var player=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"journal-test"));
        var connection=new Connection(PacketFlow.SERVERBOUND);
        try(var outgoing=new Outgoing(connection)){
            new ServerGamePacketListenerImpl(level.getServer(),connection,player);
            var data=CampaignWorldData.get(player.server);
            CampaignEvents.action(player,5);
            test.assertTrue(outgoing.snapshot(test,true).equals(CampaignJournal.Snapshot.EMPTY),"J request started the campaign");
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CampaignRegistration.JOURNAL.get()));
            player.getMainHandItem().use(level,player,InteractionHand.MAIN_HAND);
            test.assertTrue(outgoing.snapshot(test,true).equals(CampaignJournal.Snapshot.EMPTY),"Item did not open the same journal");
            test.assertTrue(data.team(player)==null && !data.hasStarter(player.getUUID()),"Journal opening assigned rewards");

            var team=data.ensureTeam(player);
            team.activeQuest="Q01b";
            team.letterMask=1;
            team.flags.addAll(java.util.List.of("city_origin","city:0","city:6"));
            CampaignJournal.witness(data,player,"L01");
            CampaignJournal.witness(data,player,"L01");
            CampaignJournal.witness(data,player,"D10");
            var initial=CampaignJournal.snapshot(data,player);
            test.assertTrue(initial.active()==1 && initial.tracked()==1 && initial.completed()==1 && initial.letters()==1
                && initial.dialogs().equals(java.util.List.of(0)) && initial.places().size()==1 && initial.place(6)==null
                && !initial.known(2),"Journal exposed unknown content or lost beginning of campaign");
            var dataBefore=data.save(new CompoundTag());
            var inventoryBefore=player.getInventory().save(new net.minecraft.nbt.ListTag());
            player.getMainHandItem().use(level,player,InteractionHand.MAIN_HAND);
            test.assertTrue(outgoing.snapshot(test,true).equals(initial),"Journal item failed in the Overworld after starting");
            CampaignEvents.action(player,5);
            test.assertTrue(outgoing.snapshot(test,true).equals(initial),"Key action failed in the Overworld after starting");
            test.assertTrue(inventoryBefore.equals(player.getInventory().save(new net.minecraft.nbt.ListTag()))
                && dataBefore.equals(data.save(new CompoundTag())),"Reading history changed inventory or saved campaign");
            test.assertTrue(!CampaignJournal.track(data,player,"Q10c",false)
                && CampaignJournal.track(data,player,"Q01b",false),"Could change tracking for a locked quest");
            CampaignJournal.send(player,false);
            test.assertTrue(outgoing.snapshot(test,false).tracked()==-1,"Tracking did not update without opening");
            var reloaded=CampaignWorldData.load(data.save(new CompoundTag()));
            test.assertTrue(CampaignJournal.snapshot(reloaded,player).equals(CampaignJournal.snapshot(data,player))
                && CampaignJournal.snapshot(reloaded,reloaded.team(player),UUID.randomUUID()).dialogs().isEmpty(),
                "Preference or personal dialogue history was lost or leaked to another member");
            team.activeQuest="Q01c";
            data.pay(team,"skiff_order");
            CampaignJournal.send(player,false);
            var updated=outgoing.snapshot(test,false);
            test.assertTrue(updated.current()==1 && updated.total()==2 && updated.tracked()==-1,"Partial progress or pin was lost");
            test.assertTrue(CampaignJournal.track(data,player,"Q01c",true),"Could not enable tracking again");
            team.activeQuest="Q02a";
            CampaignJournal.send(player,false);
            var newChapter=outgoing.snapshot(test,false);
            test.assertTrue(newChapter.tracked()==3 && CampaignJournal.notice(updated,newChapter)!=null,"Tracking did not follow the new chapter");
            for(int index=0;index<CampaignQuest.ORDER.size();index++){
                team.activeQuest=CampaignQuest.ORDER.get(index);
                var step=CampaignJournal.snapshot(data,player);
                test.assertTrue(step.active()==index && step.completed()==index && step.current()<=step.total()
                    && step.known(index) && !step.known(index+1),"Invalid journal projection at "+team.activeQuest);
            }
            team.activeQuest=CampaignQuest.DONE;
            var finale=CampaignJournal.snapshot(data,player);
            test.assertTrue(finale.completed()==30 && finale.active()==-1 && finale.known(29)
                && finale.dialogs().contains(CampaignJournal.DIALOGS.indexOf("D10")),"Finale did not release the witnessed dialogue");
        }
        test.succeed();
    }

    private static final class Outgoing implements AutoCloseable {
        private final EmbeddedChannel channel;
        Outgoing(Connection connection){
            channel=new EmbeddedChannel(connection);
            connection.setProtocol(ConnectionProtocol.PLAY);
        }
        CampaignJournal.Snapshot snapshot(GameTestHelper test,boolean open){
            channel.runPendingTasks();
            Object message;
            while((message=channel.readOutbound())!=null){
                if(!(message instanceof ClientboundCustomPayloadPacket payload)
                    || !payload.getIdentifier().equals(ForgottenOcean.id("fishing_hud")))continue;
                var data=new FriendlyByteBuf(payload.getData().copy());
                try{
                    if(data.readVarInt()!=11)continue;
                    var snapshot=CampaignJournal.Snapshot.read(data);
                    test.assertTrue(data.readBoolean()==open && data.readableBytes()==0,"Unexpected journal packet flags or size");
                    return snapshot;
                }finally{data.release();}
            }
            throw new AssertionError("Missing journal state packet");
        }
        @Override public void close(){channel.finishAndReleaseAll();}
    }
}

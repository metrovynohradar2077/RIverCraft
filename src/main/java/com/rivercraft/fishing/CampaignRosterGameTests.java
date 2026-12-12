package com.rivercraft.fishing;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class CampaignRosterGameTests {
    @GameTest(template="tidal_pool",timeoutTicks=100)
    public static void battleRosterCannotChangeThroughInvites(GameTestHelper test){
        var level=test.getLevel();
        var data=CampaignWorldData.get(level.getServer());
        var channels=new java.util.ArrayList<EmbeddedChannel>();
        var leader=player(level,"roster-leader",channels);
        var guest=player(level,"roster-guest",channels);
        level.addNewPlayer(leader);level.addNewPlayer(guest);
        try{
            var team=data.ensureTeam(leader);
            team.activeQuest="Q10a";team.victoryCommitted=false;
            test.assertTrue("battle".equals(data.invite(leader,guest)),
                "A battle-locked crew can invite a new member");
            test.assertTrue(data.team(guest)==null,"Guest joined during a locked invitation");

            team.activeQuest="Q09a";
            test.assertTrue(data.invite(leader,guest).isEmpty(),"Normal crew invitation failed");
            team.activeQuest="Q10b";
            test.assertTrue("battle".equals(data.accept(guest)),
                "A stale invitation can add a member after the final battle starts");
            test.assertTrue(data.team(guest)==null,"Stale battle invitation changed membership");

            team.victoryCommitted=true;
            test.assertTrue(data.accept(guest).isEmpty() && data.team(guest)==team,
                "Invitation no longer works after the crew victory");
        }finally{
            level.removePlayerImmediately(leader,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(guest,Entity.RemovalReason.DISCARDED);
            for(var channel:channels)channel.finishAndReleaseAll();
        }
        test.succeed();
    }

    private static ServerPlayer player(net.minecraft.server.level.ServerLevel level,String name,java.util.List<EmbeddedChannel> channels){
        var player=new ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),name));
        var connection=new Connection(PacketFlow.SERVERBOUND);
        channels.add(new EmbeddedChannel(connection));
        new ServerGamePacketListenerImpl(level.getServer(),connection,player);
        return player;
    }
}

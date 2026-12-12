package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class OceanGameTests {
    @GameTest(template="tidal_pool")
    public static void oceanTerrain(GameTestHelper test) {
        ServerLevel sea = test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null, "Ocean dimension missing");
        var source = sea.getChunkSource();
        var generator = source.getGenerator();
        int islands = 0, submerged = 0;
        BlockPos water = null;
        for (int i=0;i<192;i++) {
            int x=(i%16-8)*257, z=(i/16-6)*271;
            int floor = generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,sea,source.randomState());
            if (floor>63) islands++;
            if (floor<60) { submerged++; water = new BlockPos(x,62,z); }
        }
        test.assertTrue(islands>0 && submerged>islands,"Expected islands and predominantly open sea: "+islands+" / "+submerged);
        test.assertTrue(sea.getFluidState(water).getFluidType()==ForgottenOcean.TYPE.get(),"Expected astral water at sea level");
        test.assertTrue(sea.getRecipeManager().byKey(ForgottenOcean.id("ocean_heart")).isPresent(),"Missing heart recipe");
        for(String name:new String[]{"astral_stairs","astral_slab","tideworn_slate_stairs","tideworn_slate_slab","royal_marble_stairs","royal_marble_slab"})
            test.assertTrue(sea.getRecipeManager().byKey(ForgottenOcean.id(name)).isPresent(),"Missing city recipe: "+name);
        for(String name:new String[]{"rod_float","bait_worm","raw_fillet_smelting","raw_fillet_smoking","raw_fillet_campfire_cooking","abyssal_ingot_blasting"})
            test.assertTrue(sea.getRecipeManager().byKey(ForgottenOcean.id(name)).isPresent(),"Missing representative recipe: "+name);
        test.assertTrue(sea.getRecipeManager().byKey(new net.minecraft.resources.ResourceLocation("minecraft","oak_planks")).isPresent(),"Missing vanilla recipe");
        test.assertTrue(sea.getServer().getAdvancements().getAdvancement(ForgottenOcean.id("voyage/lighthouse"))!=null,"Missing lighthouse advancement");
        test.assertTrue(sea.getServer().getAdvancements().getAdvancement(ForgottenOcean.id("voyage/salvage"))!=null,"Missing salvage advancement");
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=200)
    public static void starterMaterials(GameTestHelper test) {
        ServerLevel sea = test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea != null, "Ocean dimension missing");
        var slate = ForgeRegistries.BLOCKS.getValue(ForgottenOcean.id("tideworn_slate"));
        int logs = 0, reeds = 0, sand = 0, slateBlocks = 0, ore = 0;
        var pos = new BlockPos.MutableBlockPos();
        // Cover the inland half of the starter island and its beach within walking distance.
        for (int cx = -3; cx <= 2; cx++) for (int cz = -3; cz <= 2; cz++) {
            var chunk = sea.getChunk(cx, cz);
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, dx, dz);
                if (top <= OceanLayout.WATER_TOP) continue;
                for (int y = 53; y <= top; y++) {
                    var state = chunk.getBlockState(pos.set(cx * 16 + dx, y, cz * 16 + dz));
                    if (state.is(OceanMaterials.LOG.get())) logs++;
                    if (state.is(OceanMaterials.REED.get())) reeds++;
                    if (state.is(Blocks.SAND)) sand++;
                    if (state.is(slate)) slateBlocks++;
                    if (state.is(OceanMaterials.ORE.get())) ore++;
                }
            }
        }
        test.assertTrue(logs >= 16 && reeds >= 4 && slateBlocks > 0 && ore > 0 && sand >= 64,
            "Starter materials missing: logs=" + logs + ", reeds=" + reeds + ", slate=" + slateBlocks
                + ", ore=" + ore + ", sand=" + sand);
        test.succeed();
    }
    /** The start island is independent of the seed, so the engine output can be compared with the layout model. */
    @GameTest(template="tidal_pool")
    public static void startIsland(GameTestHelper test) {
        ServerLevel sea = test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null, "Ocean dimension missing");
        var source = sea.getChunkSource();
        var generator = source.getGenerator();
        var layout = OceanLayout.forSeed(0);
        int lx = OceanLayout.START_LANDING[0], lz = OceanLayout.START_LANDING[1];
        for (int dx=-60; dx<=60; dx+=20) for (int dz=-40; dz<=100; dz+=20) {
            int x=lx+dx, z=lz+dz;
            int engine = generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,sea,source.randomState());
            int model = layout.surfaceY(x,z)+1;
            // Land does not depend on the world seed; the seabed depth does, so water is only checked to stay below the surface.
            if (model>64) test.assertTrue(engine==model, "Engine terrain differs from the layout at "+x+","+z+": "+engine+" vs "+model);
            else test.assertTrue((engine>63)==(model>63), "Engine and layout disagree about land at "+x+","+z+": "+engine+" vs "+model);
        }
        test.assertTrue(generator.getBaseHeight(lx,lz,Heightmap.Types.OCEAN_FLOOR_WG,sea,source.randomState())>=64, "Landing is not dry land");
        var biome = generator.getBiomeSource().getNoiseBiome(lx>>2,16,lz>>2,source.randomState().sampler());
        test.assertTrue(biome.is(ForgottenOcean.id("forgotten_lighthouse")), "Start island is not in the forest biome: "+biome.unwrapKey());
        test.succeed();
    }
    @GameTest(template="tidal_pool")
    public static void roundTrip(GameTestHelper test) {
        var level=test.getLevel();
        var player=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"ocean-test"));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),connection,player);
        level.addNewPlayer(player);
        var origin=test.absolutePos(new BlockPos(1,1,1));
        var gate=ForgottenOcean.GATE.get();
        level.setBlockAndUpdate(origin,gate.defaultBlockState());
        gate.use(gate.defaultBlockState(),level,origin,player,net.minecraft.world.InteractionHand.MAIN_HAND,null);
        test.assertTrue(player.level().dimension()==ForgottenOcean.LEVEL,"Entry failed");
        var landing=player.blockPosition().below();
        test.assertTrue(player.level().getBlockState(landing).is(gate),"Missing return gate");
        test.assertTrue(player.level().getFluidState(landing.below()).isEmpty() && !player.level().getBlockState(landing.below()).isAir(),"Arrival gate is not on dry ground");
        gate.use(gate.defaultBlockState(),player.level(),landing,player,net.minecraft.world.InteractionHand.MAIN_HAND,null);
        test.assertTrue(player.level()==level && player.blockPosition().distSqr(origin)<49,"Return failed");
        level.removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        channel.finishAndReleaseAll();
        test.succeed();
    }

    @GameTest(template="tidal_pool")
    public static void portalIdempotent(GameTestHelper test) {
        var level=test.getLevel();
        ServerLevel sea = level.getServer().getLevel(ForgottenOcean.LEVEL);
        var p1=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"portal-p1"));
        var c1=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var ch1=new io.netty.channel.embedded.EmbeddedChannel(c1);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),c1,p1);
        level.addNewPlayer(p1);
        var p2=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"portal-p2"));
        var c2=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var ch2=new io.netty.channel.embedded.EmbeddedChannel(c2);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),c2,p2);
        level.addNewPlayer(p2);
        var origin=test.absolutePos(new BlockPos(2,1,2));
        var gate=ForgottenOcean.GATE.get();
        level.setBlockAndUpdate(origin,gate.defaultBlockState());
        BlockPos roof = null;
        net.minecraft.world.level.block.state.BlockState prevRoof = null;
        try {
            gate.use(gate.defaultBlockState(),level,origin,p1,net.minecraft.world.InteractionHand.MAIN_HAND,null);
            test.assertTrue(p1.level().dimension()==ForgottenOcean.LEVEL,"Initial entry failed");
            BlockPos landing = p1.blockPosition().below();
            test.assertTrue(sea.getBlockState(landing).is(gate),"Missing ocean gate");
            // Load chunk at matching Overworld coords AND place a roof 3 blocks above the gate
            sea.getChunkAt(origin);
            roof = landing.above(3);
            prevRoof = sea.getBlockState(roof);
            sea.setBlockAndUpdate(roof, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
            int before = countGates(sea, landing, 12) + countGates(sea, origin, 8);
            for (int trip = 0; trip < 3; trip++) {
                gate.use(gate.defaultBlockState(),sea,landing,p1,net.minecraft.world.InteractionHand.MAIN_HAND,null);
                test.assertTrue(p1.level()==level,"Return "+trip+" failed");
                gate.use(gate.defaultBlockState(),level,origin,p1,net.minecraft.world.InteractionHand.MAIN_HAND,null);
                test.assertTrue(p1.level()==sea && p1.blockPosition().distSqr(landing.above())<=9,"Re-entry "+trip+" drifted");
            }
            gate.use(gate.defaultBlockState(),level,origin,p2,net.minecraft.world.InteractionHand.MAIN_HAND,null);
            test.assertTrue(p2.level()==sea && p2.blockPosition().distSqr(landing.above())<=9,"Multiplayer entry drifted");
            int after = countGates(sea, landing, 12) + countGates(sea, origin, 8);
            test.assertTrue(after == before, "Duplicate portal blocks created: before="+before+" after="+after);
            var saved = OceanGate.PortalData.get(level.getServer()).save(new net.minecraft.nbt.CompoundTag());
            test.assertTrue(saved.contains("StartGate",4) && saved.getList("Links",10).size()>0,"PortalData not persisted");
        } finally {
            if (roof != null && prevRoof != null) sea.setBlockAndUpdate(roof, prevRoof);
            p1.serverLevel().removePlayerImmediately(p1,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            p2.serverLevel().removePlayerImmediately(p2,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            ch1.finishAndReleaseAll();
            ch2.finishAndReleaseAll();
        }
        test.succeed();
    }

    private static int countGates(ServerLevel sea, BlockPos center, int radius) {
        var gate = ForgottenOcean.GATE.get();
        int found = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            int cx = (center.getX() + dx) >> 4, cz = (center.getZ() + dz) >> 4;
            if (!sea.getChunkSource().hasChunk(cx, cz)) continue;
            for (int y = sea.getSeaLevel() - 4; y <= sea.getSeaLevel() + 36; y++) {
                if (sea.getBlockState(pos.set(center.getX() + dx, y, center.getZ() + dz)).is(gate)) found++;
            }
        }
        return found;
    }

    @GameTest(template="tidal_pool")
    public static void heartIngredients(GameTestHelper test) {
        var grid=new net.minecraft.world.inventory.TransientCraftingContainer(new net.minecraft.world.inventory.AbstractContainerMenu(null,-1) {
            public boolean stillValid(net.minecraft.world.entity.player.Player p) { return true; }
            public net.minecraft.world.item.ItemStack quickMoveStack(net.minecraft.world.entity.player.Player p,int slot) { return net.minecraft.world.item.ItemStack.EMPTY; }
        },3,3);
        var items=java.util.List.of(RiverCraft.TROPHY_WATER.get(),RiverCraft.TROPHY_LAVA.get(),RiverCraft.TROPHY_VOID.get(),RiverCraft.PEARL.get(),RiverCraft.ASTRAL_LEVIATHAN.get());
        for(int i=0;i<9;i++) grid.setItem(i,new net.minecraft.world.item.ItemStack(i<5?items.get(i):net.minecraft.world.item.Items.CRYING_OBSIDIAN));
        var recipe=new OceanHeartRecipe(ForgottenOcean.id("ocean_heart"),net.minecraft.world.item.crafting.CraftingBookCategory.MISC);
        var tag=grid.getItem(4).getOrCreateTag();
        tag.putDouble("rc_weight",26.6);
        test.assertTrue(!recipe.matches(grid,test.getLevel()),"Missing trophy flag accepted");
        tag.putBoolean("rc_trophy",true);
        test.assertTrue(recipe.matches(grid,test.getLevel()),"Threshold trophy rejected");
        tag.putDouble("rc_weight",26.59);
        test.assertTrue(!recipe.matches(grid,test.getLevel()),"Underweight fish accepted");
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=160)
    public static void oceanEntrySingleHopAndStarterKit(GameTestHelper test) {
        var overworld = test.getLevel();
        var server = overworld.getServer();
        var player = new net.minecraft.server.level.ServerPlayer(server, overworld,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "entry-732"));
        var conn = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var ch = new io.netty.channel.embedded.EmbeddedChannel(conn);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server, conn, player);
        overworld.addNewPlayer(player);
        try {
            var data = CampaignWorldData.get(server);
            // 1. Before entering Forgotten Ocean, campaign must NOT activate in Overworld.
            test.assertTrue(data.team(player) == null, "Campaign activated before entering Forgotten Ocean");
            test.assertTrue(countItem(player, CampaignRegistration.JOURNAL.get()) == 0, "Journal granted in Overworld");

            // 2. Single-hop portal transition into Forgotten Ocean.
            var origin = test.absolutePos(new BlockPos(2, 1, 2));
            var gate = ForgottenOcean.GATE.get();
            overworld.setBlockAndUpdate(origin, gate.defaultBlockState());
            gate.use(gate.defaultBlockState(), overworld, origin, player, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            test.assertTrue(player.level().dimension() == ForgottenOcean.LEVEL, "Failed to enter Forgotten Ocean");
            var landPos = player.position();
            var team = data.team(player);
            test.assertTrue(team != null && team.flags.contains("city:0"), "Starter site not prepared before portal arrival");
            // Call enterOcean synchronously (in case Forge event fired or not in test harness) & check atomic kit.
            CampaignEvents.enterOcean(player);
            int journalsAfter1 = countItem(player, CampaignRegistration.JOURNAL.get());
            int rodsAfter1 = countRods(player);
            var oceanAdv = server.getAdvancements().getAdvancement(ForgottenOcean.id("voyage/ocean"));
            test.assertTrue(journalsAfter1 == 1, "Expected exactly 1 journal on first entry, got " + journalsAfter1);
            test.assertTrue(rodsAfter1 == 1, "Expected exactly 1 starter rod on first entry, got " + rodsAfter1);
            test.assertTrue(oceanAdv != null && player.getAdvancements().getOrStartProgress(oceanAdv).isDone(),
                "voyage/ocean advancement not awarded synchronously on first entry");

            // 3. Delayed CampaignCities.arrive() must NOT trigger a secondary teleport after portal arrival.
            CampaignCities.arrive(player, team);
            test.assertTrue(player.position().distanceToSqr(landPos) < 1e-4, "Secondary teleport occurred after portal entry");

            // 4. Re-entry & quest progression must NEVER duplicate starter items or reset progress.
            team.activeQuest = "Q01b";
            var gatePos = player.blockPosition().below();
            gate.use(gate.defaultBlockState(), player.level(), gatePos, player, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            test.assertTrue(player.level() == overworld, "Return to overworld failed");
            var journalOutside=CampaignJournal.snapshot(data,player);
            test.assertTrue(journalOutside.started() && journalOutside.active()==1,"Journal unavailable after the return portal");
            gate.use(gate.defaultBlockState(), overworld, origin, player, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            test.assertTrue(player.level().dimension() == ForgottenOcean.LEVEL, "Re-entry into Forgotten Ocean failed");
            CampaignEvents.enterOcean(player);
            test.assertTrue(countItem(player, CampaignRegistration.JOURNAL.get()) == 1, "Journal duplicated on re-entry");
            test.assertTrue(countRods(player) == 1, "Starter rod duplicated on re-entry");
            test.assertTrue("Q01b".equals(data.team(player).activeQuest), "Quest progress reset on re-entry");
            test.assertTrue(CampaignJournal.snapshot(data,player).active()==journalOutside.active(),"Journal progress reset on re-entry");
        } finally {
            if (player.level() instanceof ServerLevel sl)
                sl.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            ch.finishAndReleaseAll();
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=160)
    public static void firstCatchDoesNotTeleportPlayer(GameTestHelper test) {
        var overworld = test.getLevel();
        var server = overworld.getServer();
        var player = new net.minecraft.server.level.ServerPlayer(server, overworld,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "catch-733"));
        var conn = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var ch = new io.netty.channel.embedded.EmbeddedChannel(conn);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server, conn, player);
        overworld.addNewPlayer(player);
        FishingShip ship = null;
        try {
            var origin = test.absolutePos(new BlockPos(2, 1, 2));
            var gate = ForgottenOcean.GATE.get();
            overworld.setBlockAndUpdate(origin, gate.defaultBlockState());
            gate.use(gate.defaultBlockState(), overworld, origin, player, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            var sea = server.getLevel(ForgottenOcean.LEVEL);
            test.assertTrue(sea != null && player.level() == sea, "Player failed to enter Forgotten Ocean");
            var team = CampaignEvents.enterOcean(player);
            test.assertTrue("Q01a".equals(team.activeQuest), "Expected initial quest Q01a, got " + team.activeQuest);

            // Sail far away (>140 blocks) from starter island and sit aboard a ship while fishing.
            double farX = team.anchorX + 148.5;
            double farZ = team.anchorZ + 12.5;
            double seaY = sea.getSeaLevel() + 0.05;
            ship = new FishingShip(Ships.TYPE.get(), sea);
            ship.setPos(farX, seaY, farZ);
            sea.addFreshEntity(ship);
            player.setPos(farX, seaY + 1.0, farZ);
            player.startRiding(ship, true);
            var beforePlayer = player.position();
            var beforeShip = ship.position();

            // First fish catch advances Q01a -> Q01b and triggers dialog L01; MUST NOT teleport player or ship!
            CampaignEvents.fishLanded(player, null, new net.minecraft.world.item.ItemStack(RiverCraft.ASTRAL_LEVIATHAN.get()));
            CampaignCities.arrive(player, team);
            CampaignScenes.ensure(player, team);
            test.assertTrue("Q01b".equals(team.activeQuest), "First catch did not advance Q01a -> Q01b: " + team.activeQuest);
            var journal=CampaignJournal.snapshot(CampaignWorldData.get(server),player);
            test.assertTrue(journal.completed()==1 && journal.active()==1 && journal.letters()==1
                && journal.dialogs().contains(CampaignJournal.DIALOGS.indexOf("L01")), "Journal did not receive the first catch and letter");
            test.assertTrue(player.getVehicle() == ship, "Player was ejected from ship on first catch");
            test.assertTrue(player.position().distanceToSqr(beforePlayer) < 1e-4,
                "First catch teleported player: before=" + beforePlayer + " after=" + player.position());
            test.assertTrue(ship.position().distanceToSqr(beforeShip) < 1e-4,
                "First catch teleported ship: before=" + beforeShip + " after=" + ship.position());

            // Also verify subsequent quest city transition does NOT force-teleport the player.
            player.stopRiding();
            player.setPos(farX + 10.0, seaY + 2.0, farZ + 10.0);
            var shorePos = player.position();
            team.activeQuest = "Q02a"; // Island 1 (Beacon)
            CampaignCities.arrive(player, team);
            test.assertTrue(player.position().distanceToSqr(shorePos) < 1e-4,
                "Quest transition Q02a force-teleported player: before=" + shorePos + " after=" + player.position());
        } finally {
            if (ship != null && !ship.isRemoved()) ship.discard();
            if (player.level() instanceof ServerLevel sl)
                sl.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            ch.finishAndReleaseAll();
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=160)
    public static void starterGateNoDuplicatesAndLegacyCleanup(GameTestHelper test) {
        var overworld = test.getLevel();
        var server = overworld.getServer();
        var sea = server.getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea != null, "Forgotten Ocean missing");
        var p1 = new net.minecraft.server.level.ServerPlayer(server, overworld,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "gate-a-733"));
        var p2 = new net.minecraft.server.level.ServerPlayer(server, overworld,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "gate-b-733"));
        var c1 = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var c2 = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var ch1 = new io.netty.channel.embedded.EmbeddedChannel(c1);
        var ch2 = new io.netty.channel.embedded.EmbeddedChannel(c2);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server, c1, p1);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server, c2, p2);
        overworld.addNewPlayer(p1);
        overworld.addNewPlayer(p2);
        BlockPos shrinePos = null;
        BlockPos shrineBase = null;
        BlockPos dupPos = null;
        try {
            var gate = ForgottenOcean.GATE.get();
            var origin1 = test.absolutePos(new BlockPos(2, 1, 2));
            var origin2 = test.absolutePos(new BlockPos(4, 1, 2));
            overworld.setBlockAndUpdate(origin1, gate.defaultBlockState());
            overworld.setBlockAndUpdate(origin2, gate.defaultBlockState());

            gate.use(gate.defaultBlockState(), overworld, origin1, p1, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            test.assertTrue(p1.level() == sea, "p1 failed to enter ocean");
            BlockPos canonical = p1.blockPosition().below();
            test.assertTrue(sea.getBlockState(canonical).is(gate), "Canonical starter gate missing at " + canonical);

            // Plant a simulated legacy duplicate on natural grass/dirt (18 blocks away) AND a player-built shrine (22 blocks away).
            dupPos = canonical.offset(18, 0, 4);
            sea.getChunk(dupPos);
            sea.setBlockAndUpdate(dupPos.below(), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
            sea.setBlockAndUpdate(dupPos, gate.defaultBlockState());

            shrinePos = canonical.offset(-20, 0, 6);
            shrineBase = shrinePos.below();
            sea.getChunk(shrinePos);
            sea.setBlockAndUpdate(shrineBase, net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState());
            sea.setBlockAndUpdate(shrinePos, gate.defaultBlockState());

            // Second player enters via a second Overworld portal: must reuse canonical gate, remove natural duplicate, preserve player shrine!
            gate.use(gate.defaultBlockState(), overworld, origin2, p2, net.minecraft.world.InteractionHand.MAIN_HAND, null);
            test.assertTrue(p2.level() == sea && p2.blockPosition().distSqr(canonical.above()) <= 9,
                "p2 did not arrive at canonical starter gate: " + p2.blockPosition() + " vs " + canonical);
            test.assertTrue(!sea.getBlockState(dupPos).is(gate),
                "Legacy duplicate gate on natural terrain was NOT cleaned up at " + dupPos);
            test.assertTrue(sea.getBlockState(shrinePos).is(gate),
                "Player-built shrine gate was mistakenly deleted at " + shrinePos);
            test.assertTrue(sea.getBlockState(canonical).is(gate), "Canonical gate was lost");
        } finally {
            if (shrinePos != null) sea.setBlockAndUpdate(shrinePos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            if (shrineBase != null) sea.setBlockAndUpdate(shrineBase, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            if (dupPos != null && sea.getBlockState(dupPos).is(ForgottenOcean.GATE.get()))
                sea.setBlockAndUpdate(dupPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            if (p1.level() instanceof ServerLevel sl)
                sl.removePlayerImmediately(p1, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            if (p2.level() instanceof ServerLevel sl)
                sl.removePlayerImmediately(p2, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            ch1.finishAndReleaseAll();
            ch2.finishAndReleaseAll();
        }
        test.succeed();
    }

    @GameTest(template="tidal_pool", timeoutTicks=200)
    public static void sharedCityIsNotRebuilt(GameTestHelper test) {
        ServerLevel sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        test.assertTrue(sea!=null,"Forgotten Ocean missing");
        var first=new CampaignWorldData.Team(java.util.UUID.randomUUID(),java.util.UUID.randomUUID());
        var second=new CampaignWorldData.Team(java.util.UUID.randomUUID(),java.util.UUID.randomUUID());
        for(var team:java.util.List.of(first,second)){
            team.homeX=12000.5;team.homeY=sea.getSeaLevel()+2;team.homeZ=12000.5;
            team.anchorX=team.homeX;team.anchorY=team.homeY;team.anchorZ=team.homeZ;
            team.activeQuest="Q02b";team.flags.add("city_origin");team.flags.add("cities_v3");
        }
        test.assertTrue(CampaignCities.prepare(sea,first),"Initial shared city was not generated");
        int ground=sea.getSeaLevel()+1;
        BlockPos floor=new BlockPos(12000+256-52,ground+1,12000-13);
        sea.setBlockAndUpdate(floor,Blocks.GOLD_BLOCK.defaultBlockState());
        boolean rebuilt=CampaignCities.prepare(sea,second);
        var center=new BlockPos(12000+256,ground,12000);
        var area=new net.minecraft.world.phys.AABB(center).inflate(100,40,100);
        int secondResidents=sea.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,area,
            villager->villager.getTags().contains("rivercraft_team:"+second.id)).size();
        test.assertTrue(second.flags.contains("city:1") && second.flags.contains("city_decor_v1:1"),
            "Second team cannot access the shared city in its journal");
        test.assertTrue(!rebuilt && sea.getBlockState(floor).is(Blocks.GOLD_BLOCK) && secondResidents==0,
            "Shared city was rebuilt: rebuilt="+rebuilt+", player floor preserved="+sea.getBlockState(floor).is(Blocks.GOLD_BLOCK)
                +", duplicate residents="+secondResidents);
        var data=CampaignWorldData.get(sea.getServer());
        var restored=CampaignWorldData.load(data.save(new net.minecraft.nbt.CompoundTag()));
        test.assertTrue(restored.hasCitySiteFlag(first,1,"built") && restored.hasCitySiteFlag(second,1,"decor_v1"),
            "Shared city markers were not persisted");
        var legacy=new CampaignWorldData.Team(java.util.UUID.randomUUID(),java.util.UUID.randomUUID());
        legacy.homeX=first.homeX;legacy.homeY=first.homeY;legacy.homeZ=first.homeZ;
        legacy.anchorX=legacy.homeX;legacy.anchorY=legacy.homeY;legacy.anchorZ=legacy.homeZ;legacy.activeQuest="Q02b";
        legacy.flags.add("city_origin");legacy.flags.add("cities_v2");legacy.flags.add("city:1");
        boolean legacyRebuilt=CampaignCities.prepare(sea,legacy);
        test.assertTrue(!legacyRebuilt && sea.getBlockState(floor).is(Blocks.GOLD_BLOCK),
            "Late legacy migration damaged the current shared city");
        var decorated=new CampaignWorldData.Team(java.util.UUID.randomUUID(),java.util.UUID.randomUUID());
        decorated.homeX=24000.5;decorated.homeY=sea.getSeaLevel()+2;decorated.homeZ=24000.5;
        decorated.anchorX=decorated.homeX;decorated.anchorY=decorated.homeY;decorated.anchorZ=decorated.homeZ;
        decorated.activeQuest="Q02b";decorated.flags.add("city_origin");decorated.flags.add("cities_v3");
        decorated.flags.add("shore_v1");decorated.flags.add("city:1");decorated.flags.add("city_decor_v1:1");
        int decoratedCx=24000+256,decoratedCz=24000;
        BlockPos oldFloor=new BlockPos(decoratedCx-52,ground+4,decoratedCz-13);
        BlockPos oldLamp=new BlockPos(decoratedCx-52,ground+3,decoratedCz-13);
        sea.setBlockAndUpdate(oldLamp,Blocks.AIR.defaultBlockState());
        sea.setBlockAndUpdate(oldFloor,Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING,true));
        test.assertTrue(!CampaignCities.prepare(sea,decorated),"Registered 7.4.3 city was generated again");
        test.assertTrue(sea.getBlockState(oldFloor).is(Blocks.LANTERN),
            "7.4.3 decoration marker was not migrated without repeating interior changes");
        test.succeed();
    }

    private static int countItem(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.item.Item item) {
        int total = 0;
        for (var s : p.getInventory().items) if (s.is(item)) total += s.getCount();
        return total;
    }

    private static int countRods(net.minecraft.server.level.ServerPlayer p) {
        int total = 0;
        for (var s : p.getInventory().items) if (s.getItem() instanceof TackleRod) total += s.getCount();
        return total;
    }
}

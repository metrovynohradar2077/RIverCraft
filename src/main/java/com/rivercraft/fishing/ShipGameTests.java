package com.rivercraft.fishing;

import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder(RiverCraft.ID)
@PrefixGameTestTemplate(false)
public final class ShipGameTests {
    @GameTest(template="tidal_pool")
    public static void polishedExpedition(GameTestHelper test) {
        var sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var ship=Ships.TYPE.get().create(sea);
        var player=new net.minecraft.server.level.ServerPlayer(sea.getServer(),sea,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"map-tester"));
        ship.upgrade();
        ship.setPos(0,90,15);
        player.setPos(0,91,15);
        ship.owner=player.getUUID();
        var nav=new ShipCabinMenu(1,player.getInventory(),ship,ShipCabinMenu.Page.CHART,java.util.List.of());
        for(int i=1;i<=8;i++) {
            test.assertTrue(nav.clickMenuButton(player,ShipCabinMenu.FLAG)
                && ship.getEntityData().get(FishingShip.FLAG)==i,"Flag change did not synchronize through entity data "+i);
        }
        test.assertTrue(nav.clickMenuButton(player,ShipCabinMenu.FLAG) && ship.getEntityData().get(FishingShip.FLAG)==0,
            "Flag controls did not wrap");
        nav.clickMenuButton(player,ShipCabinMenu.FLAG);
        nav.clickMenuButton(player,ShipCabinMenu.MARK);
        nav.renamePoint(player,0,"  Porlock Bay  ");
        var here=ship.chunkPosition();
        sea.getChunk(here.x,here.z);
        var coast=new net.minecraft.world.level.ChunkPos(here.x+4,here.z);
        sea.getChunk(coast.x,coast.z);
        test.assertTrue(sea.getChunkSource().getChunkNow(here.x+10000,here.z+10000)==null,"Unexpected survey setup");
        ship.surveyChart();
        byte[] sheet=ship.chart.tiles().get(here.toLong());
        int surveyWidth=2*ShipChart.SURVEY_RADIUS+1;
        test.assertTrue(sheet!=null && sheet.length==16 && ship.chart.tiles().containsKey(coast.toLong())
            && ship.chart.tiles().size()<=surveyWidth*surveyWidth
            && sea.getChunkSource().getChunkNow(here.x+10000,here.z+10000)==null,"Survey missed nearby terrain or loaded distant chunks");
        var next=new net.minecraft.world.level.ChunkPos(here.x+10,here.z);
        sea.getChunk(next.x,next.z);
        ship.setPos(next.getMiddleBlockX(),90,next.getMiddleBlockZ());
        ship.surveyChart();
        test.assertTrue(ship.chart.tiles().get(here.toLong())==sheet && ship.chart.tiles().containsKey(next.toLong()),
            "Travelling or reopening the chart must accumulate surveyed coast");
        ship.setPos(0,90,15);
        var bytes=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            ship.chart.encode(bytes);
            var clientChart=new ShipChart();
            clientChart.decode(bytes);
            test.assertTrue(java.util.Arrays.equals(sheet,clientChart.tiles().get(here.toLong())) && bytes.readableBytes()==0,
                "Client chart payload differs from server");
        } finally { bytes.release(); }
        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.WELL.item.get()));
        var well=new ShipCabinMenu(2,player.getInventory(),ship,ShipCabinMenu.Page.WELL,java.util.List.of());
        var caught=new ItemStack(ForgottenOcean.CRYSTAL_RAY.get());
        caught.getOrCreateTag().putDouble("rc_weight",24.5);
        caught.getOrCreateTag().putBoolean("rc_trophy",true);
        var original=caught.copy();
        var disabled=caught.copy();
        ship.recordCatch(player,disabled);
        test.assertTrue(ItemStack.matches(disabled,original),"Automatic storage was enabled on an existing boat");
        test.assertTrue(well.clickMenuButton(player,ShipCabinMenu.AUTO),"Automatic storage could not be enabled");
        ship.recordCatch(player,caught);
        ship.recordCatch(player,caught);
        test.assertTrue(caught.isEmpty() && ItemStack.matches(ship.hold.getItem(FishingShip.WELL),original)
            && ship.log.fish==2 && ship.log.totalKg==49,"Storage changed catch data or counted it twice");
        for(int i=FishingShip.WELL+1;i<FishingShip.ART;i++)ship.hold.setItem(i,new ItemStack(RiverCraft.PERCH.get()));
        var fallback=original.copy();
        fallback.getOrCreateTag().putDouble("rc_weight",24.9);
        ship.recordCatch(player,fallback);
        test.assertTrue(!fallback.isEmpty() && ship.log.fish==3,"Full well swallowed the catch or missed the journal entry");
        ship.owner=java.util.UUID.randomUUID();
        var guest=original.copy();
        ship.recordCatch(player,guest);
        test.assertTrue(ItemStack.matches(guest,original),"Unauthorized angler stored fish in a private well");
        var tag=new CompoundTag();
        ship.addAdditionalSaveData(tag);
        var key=java.util.UUID.randomUUID();
        ShipPacking.get(player).put(key,tag);
        var restored=Ships.TYPE.get().create(sea);
        restored.readAdditionalSaveData(ShipPacking.get(player).take(key));
        test.assertTrue(restored.autoWell && restored.getEntityData().get(FishingShip.FLAG)==1
            && restored.log.labels().equals(java.util.List.of("Porlock Bay"))
            && java.util.Arrays.equals(sheet,restored.chart.tiles().get(here.toLong()))
            && ItemStack.matches(restored.hold.getItem(FishingShip.WELL),original),"Polish data was lost through packing");
        test.succeed();
    }

    @GameTest(template="tidal_pool")
    public static void deckFishingAutoWell(GameTestHelper test) {
        var sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var at=test.absolutePos(new net.minecraft.core.BlockPos(1,2,1)).offset(4000,0,4000).atY(140);
        sea.getChunkAt(at);
        var ship=Ships.TYPE.get().create(sea);
        ship.upgrade();ship.upgrade();
        ship.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        var player=new net.minecraft.server.level.ServerPlayer(sea.getServer(),sea,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"standing-angler"));
        ship.owner=player.getUUID();
        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.WELL.item.get()));
        ship.hold.setItem(FishingShip.RIG+1,new ItemStack(Ships.Rig.ANCHOR.item.get()));
        ship.toggleAnchor();
        sea.addFreshEntity(ship);
        try{
            var fish=new ItemStack(ForgottenOcean.CRYSTAL_RAY.get());
            fish.getOrCreateTag().putDouble("rc_weight",26.75);
            for(float yaw:new float[]{0,41,117,249}){
                ship.setYRot(yaw);
                player.setPos(ship.deckPose().world(new net.minecraft.world.phys.Vec3(.4,ShipDeck.floor(ship.tier())+.24,1.7)));
                test.assertTrue(!player.isPassenger() && FishingShip.fishingPlatform(player)==ship,
                    "Standing angler not recognized at heading "+yaw);
                var menu=new ShipMenu(42,player.getInventory(),ship,null);
                if(!ship.autoWell)test.assertTrue(menu.clickMenuButton(player,ShipMenu.AUTO_WELL),"Main menu cannot enable auto stow");
                var caught=fish.copy();
                long count=ship.log.fish;
                FishingSessions.recordLandedFish(player,ship.getUUID(),caught);
                test.assertTrue(caught.isEmpty() && ship.log.fish==count+1,
                    "Catch not moved or recorded exactly once");
                player.setPos(ship.deckPose().world(new net.minecraft.world.phys.Vec3(3.65,ShipDeck.floor(ship.tier())+.08,0)));
                var fromWater=fish.copy();
                FishingSessions.recordLandedFish(player,ship.getUUID(),fromWater);
                test.assertTrue(!fromWater.isEmpty() && ship.log.fish==count+1,"Player beside hull was counted aboard");
            }
            var stored=new ShipMenu(43,player.getInventory(),ship,null).wellStats();
            test.assertTrue(stored.fish()==4 && stored.weight()==107,"Well count or weight differs from the four catches");
        }finally{ship.discard();}
        test.succeed();
    }

    @GameTest(template="tidal_pool")
    public static void floatingHomeData(GameTestHelper test) {
        var sea=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var ship=Ships.TYPE.get().create(sea);
        ship.upgrade();
        var player=new net.minecraft.server.level.ServerPlayer(sea.getServer(),sea,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"galley-tester"));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        connection.setProtocol(net.minecraft.network.ConnectionProtocol.PLAY);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(sea.getServer(),connection,player);
        ship.owner=player.getUUID();
        ship.setPos(4200,90,4200);
        player.setPos(4200,91,4200);
        var old=new CompoundTag();
        old.putInt("Tier",2);
        old.putUUID("Captain",player.getUUID());
        ship.readAdditionalSaveData(old);
        test.assertTrue(ship.galley.isEmpty() && ship.log.points().isEmpty() && ship.log.fish==0,"Wrong old-world defaults");
        test.assertTrue(!ShipCabinMenu.Page.GALLEY.available(ship) && ShipCabinMenu.Page.REPAIR.available(ship),"Incorrect class features");
        ship.upgrade();
        var meal=new ShipCabinMenu(1,player.getInventory(),ship,ShipCabinMenu.Page.GALLEY,java.util.List.of());
        meal.getSlot(0).set(new ItemStack(RiverCraft.PERCH.get(),2));
        meal.getSlot(ShipGalley.FUEL).set(new ItemStack(Items.COAL));
        for(int i=0;i<32;i++)ship.galley.tick(sea);
        test.assertTrue(ship.galley.progress()==32 && ship.galley.getItem(ShipGalley.FUEL).isEmpty(),"Fuel or cooking time wrong");
        var nav=new ShipCabinMenu(2,player.getInventory(),ship,ShipCabinMenu.Page.CHART,java.util.List.of());
        player.getInventory().setItem(5,new ItemStack(Ships.COMPASS.get()));
        try {
            test.assertTrue(nav.clickMenuButton(player,ShipCabinMenu.MARK) && nav.clickMenuButton(player,ShipCabinMenu.BIND),
                "Could not save or bind waypoint");
        } finally {
            channel.finishAndReleaseAll();
        }
        test.assertTrue(ShipCompass.target(player.getInventory().getItem(5)).pos().getX()==4200,"Compass lost waypoint");
        ship.getEntityData().set(FishingShip.HULL,225);
        player.getInventory().setItem(0,new ItemStack(OceanMaterials.RESIN.get(),2));
        var repair=new ShipCabinMenu(3,player.getInventory(),ship,ShipCabinMenu.Page.REPAIR,java.util.List.of());
        test.assertTrue(repair.clickMenuButton(player,ShipCabinMenu.REPAIR) && player.getInventory().getItem(0).getCount()==1
            && ship.getEntityData().get(FishingShip.HULL)==ship.maxHull(),"Repair cost or cap failed");
        var perch=new ItemStack(RiverCraft.PERCH.get());
        perch.getOrCreateTag().putDouble("rc_weight",3.2);
        var ray=new ItemStack(ForgottenOcean.CRYSTAL_RAY.get());
        ray.getOrCreateTag().putDouble("rc_weight",24);
        ship.log.catchFish(perch);
        ship.log.catchFish(ray);
        var before=ship.position();
        ship.log.travel(before,before.add(.5,0,0),true);
        ship.log.travel(before,before.add(400,0,0),true);
        ship.log.travel(before,before.add(.6,0,0),false);
        ship.hold.setItem(FishingShip.RIG,new ItemStack(Ships.Rig.WELL.item.get()));
        ship.hold.setItem(FishingShip.WELL,perch);
        ship.hold.setItem(FishingShip.WELL+4,ray);
        var well=new ShipCabinMenu(4,player.getInventory(),ship,ShipCabinMenu.Page.WELL,java.util.List.of());
        test.assertTrue(well.clickMenuButton(player,ShipCabinMenu.SORT+1)
            && ItemStack.matches(well.getSlot(0).getItem(),ray)
            && ItemStack.matches(well.getSlot(1).getItem(),perch)
            && well.getSlot(4).getItem().isEmpty(),"Sorting changed or duplicated fish");
        var tag=new CompoundTag();
        ship.addAdditionalSaveData(tag); // same payload the packing ledger stores
        var key=java.util.UUID.randomUUID();
        var packing=ShipPacking.get(player);
        packing.put(key,tag);
        var restored=Ships.TYPE.get().create(sea);
        restored.readAdditionalSaveData(packing.take(key));
        test.assertTrue(packing.take(key)==null,"Packing key was reusable");
        test.assertTrue(restored.log.distance==.5 && restored.log.fish==2 && restored.log.repairs==1
            && restored.log.destination().getX()==4200 && ItemStack.matches(restored.log.largest,ray)
            && ItemStack.matches(restored.hold.getItem(FishingShip.WELL),ray),"Expedition data lost in packing");
        test.assertTrue(restored.galley.progress()==32,"Kitchen progress lost in packing");
        for(int i=0;i<68;i++)restored.galley.tick(sea);
        test.assertTrue(restored.galley.getItem(ShipGalley.RESULT).is(RiverCraft.FILLET.get())
            && restored.galley.getItem(ShipGalley.RESULT).getCount()==1 && restored.galley.getItem(0).getCount()==1,
            "Cooking consumed or produced the wrong number of items");
        restored.galley.clearContent();
        restored.galley.setItem(0,new ItemStack(RiverCraft.FILLET.get()));
        restored.galley.setItem(1,new ItemStack(Items.CARROT));
        restored.galley.setItem(2,new ItemStack(Items.KELP));
        restored.galley.setItem(3,new ItemStack(Items.BOWL));
        for(int i=0;i<200;i++)restored.galley.tick(sea);
        test.assertTrue(restored.galley.getItem(ShipGalley.RESULT).is(RiverCraft.RIVER_CHOWDER.get()),"Known ship meal did not cook");
        test.succeed();
    }

    @GameTest(template="tidal_pool")
    public static void persistAndSalvage(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var ship=Ships.TYPE.get().create(level);
        var at=test.absolutePos(new net.minecraft.core.BlockPos(1,2,1)).offset(4000,0,4000).atY(150);
        level.getChunkAt(at);
        ship.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        ship.owner=java.util.UUID.randomUUID();
        test.assertTrue(ship.cargo()==9 && ship.rigs()==0,"Invalid skiff");
        ship.upgrade();
        test.assertTrue(ship.cargo()==27 && ship.rigs()==3 && ship.fishingBonus()==10,"Invalid cutter");
        ship.upgrade();
        ship.hold.setItem(53,new ItemStack(Items.DIAMOND,13));
        ship.hold.setItem(54,new ItemStack(Ships.Rig.WELL.item.get()));
        ship.hold.setItem(55,new ItemStack(Ships.Rig.ANCHOR.item.get()));
        ship.hold.setItem(56,new ItemStack(Ships.Rig.HOLDER.item.get()));
        ship.hold.setItem(57,new ItemStack(Ships.Rig.CHARM.item.get()));
        ship.hold.setItem(69,new ItemStack(ForgottenOcean.ANCIENT_LEVIATHAN.get()));
        ship.hold.setItem(70,new ItemStack(RiverCraft.portraitAt(5)));
        ship.hold.setItem(72,new ItemStack(RiverCraft.TROPHY_WATER.get()));
        ship.toggleAnchor();ship.getEntityData().set(FishingShip.HULL,143);
        ship.getEntityData().set(FishingShip.COLOR,9);ship.setCustomName(net.minecraft.network.chat.Component.literal("Nereid"));
        var tag=new CompoundTag();test.assertTrue(ship.save(tag),"Entity serialization failed");
        var copy=(FishingShip)EntityType.loadEntityRecursive(tag,level,e->e);
        test.assertTrue(copy!=null && copy.cargo()==54 && copy.rigs()==7 && copy.anchored(),"Tier or anchor lost");
        test.assertTrue(copy.owner.equals(ship.owner) && copy.getName().getString().equals("Nereid") && copy.getEntityData().get(FishingShip.COLOR)==9,"Identity lost");
        test.assertTrue(copy.getEntityData().get(FishingShip.HULL)==143 && copy.fishingBonus()==26,"Hull or rig bonus lost");
        test.assertTrue(copy.hold.getItem(53).getCount()==13 && copy.hold.getItem(69).is(ForgottenOcean.ANCIENT_LEVIATHAN.get()) && copy.getEntityData().get(FishingShip.ART_LEFT)==5,"Slot indices lost");
        var captain=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"salvager"));
        copy.owner=captain.getUUID();
        var menu=new ShipMenu(1,captain.getInventory(),copy,null);
        test.assertTrue(!menu.holdSlot(54).mayPickup(captain) && !menu.holdSlot(57).mayPickup(captain),"Occupied module removable");
        test.assertTrue(!menu.holdSlot(60).mayPlace(new ItemStack(Ships.Rig.ANCHOR.item.get())) && !menu.holdSlot(69).mayPlace(new ItemStack(Items.STONE)),"Slot filter failed");
        level.addFreshEntity(copy);copy.kill();copy.kill();
        int salvaged=level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(at).inflate(3)).stream().map(ItemEntity::getItem).filter(s->s.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        test.assertTrue(salvaged==13,"Expected exactly 13 salvaged diamonds, got "+salvaged);
        test.succeed();
    }
    @GameTest(template="tidal_pool")
    public static void shipyardRefit(GameTestHelper test){
        var level=test.getLevel().getServer().getLevel(ForgottenOcean.LEVEL);
        var testSite=test.absolutePos(new net.minecraft.core.BlockPos(1,2,1)).offset(12000,0,12000);
        var dock=new net.minecraft.world.level.ChunkPos(testSite).getMiddleBlockPosition(level.getMaxBuildHeight()-20);
        var chunk=new net.minecraft.world.level.ChunkPos(dock);
        var forced=new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            var cell=new net.minecraft.world.level.ChunkPos(chunk.x+x,chunk.z+z);
            if(level.setChunkForced(cell.x,cell.z,true))forced.add(cell);
        }
        test.runAfterDelay(12,()->{
            try{verifyShipyardRefit(test,level,dock);}
            finally{for(var cell:forced)level.setChunkForced(cell.x,cell.z,false);}
        });
    }
    private static void verifyShipyardRefit(GameTestHelper test,net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos dock){
        var captain=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"shipwright"));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel=new io.netty.channel.embedded.EmbeddedChannel(connection);
        new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),connection,captain);
        level.setBlockAndUpdate(dock,Ships.YARD.get().defaultBlockState());
        captain.setPos(dock.getX()+.5,dock.getY()+1,dock.getZ()+.5);
        level.addNewPlayer(captain);
        var inv=captain.getInventory();
        for(var pos:net.minecraft.core.BlockPos.betweenClosed(dock.offset(1,-1,-3),dock.offset(7,0,3))){
            level.setBlock(pos,ForgottenOcean.SEA.get().defaultBlockState(),2);
            level.setBlock(pos.above(2),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
        }
        var empty=new ShipMenu(1,inv,null,dock);
        test.assertTrue(!empty.clickMenuButton(captain,0),"Free launch");
        for(var c:empty.cost())inv.add(new ItemStack(c.item(),c.count()));
        var launchCell=dock.east(4);
        var launchProbe=Ships.TYPE.get().create(level);
        launchProbe.prepareLaunch(launchCell.getX()+.5,launchCell.getY()+level.getFluidState(launchCell).getHeight(level,launchCell),launchCell.getZ()+.5);
        test.assertTrue(level.hasChunkAt(launchCell),"Launch fixture chunk is unavailable at "+launchCell);
        test.assertTrue(level.mayInteract(captain,launchCell),"Launch fixture permission denied");
        test.assertTrue(level.getFluidState(launchCell).is(net.minecraft.tags.FluidTags.WATER),"Launch fixture lacks water");
        test.assertTrue(level.getBlockState(launchCell.above()).isAir(),"Launch fixture surface is closed");
        test.assertTrue(ShipCollision.terrainClear(launchProbe,launchProbe.deckPose()),"Launch fixture intersects terrain");
        test.assertTrue(empty.clickMenuButton(captain,0),"Launch failed in the clear test berth");
        var ship=level.getEntitiesOfClass(FishingShip.class,new net.minecraft.world.phys.AABB(dock).inflate(5),
            s->captain.getUUID().equals(s.owner)).stream().findFirst().orElse(null);
        test.assertTrue(ship!=null,"Launch succeeded but the new ship is not visible in the test berth");
        // Reserve the whole refit area so a larger hull clears the yard block.
        ship.setYRot(0);
        ship.setPos(dock.getX()+6.5,dock.getY()+1,dock.getZ()+.5);
        var menu=new ShipMenu(2,inv,ship,dock);
        ship.hold.setItem(8,new ItemStack(Items.EMERALD,4));
        test.assertTrue(!menu.clickMenuButton(captain,0) && ship.tier()==1,"Unpaid upgrade");
        for (int target=2;target<=3;target++) {
            var price=menu.cost();
            if(target==3){
                inv.add(new ItemStack(Items.LIGHT_GRAY_DYE));
                test.assertTrue(menu.clickMenuButton(captain,3),"Manual gray sail rejected");
            }
            var missing=price.get(0);
            for (var c:price) if(c!=missing) inv.add(new ItemStack(c.item(),c.count()+1));
            test.assertTrue(!menu.clickMenuButton(captain,0),"Missing blueprint accepted");
            for (var c:price) if(c!=missing) test.assertTrue(inv.countItem(c.item())==c.count()+1,"Partial payment taken");
            inv.add(new ItemStack(missing.item(),missing.count()+1));
            test.assertTrue(menu.stillValid(captain) && ship.upgradeFits(),"Tier "+target+" test berth is obstructed or out of reach");
            test.assertTrue(menu.clickMenuButton(captain,0) && ship.tier()==target,"Upgrade failed for tier "+target);
            for (var c:price) {
                test.assertTrue(inv.countItem(c.item())==1,"Incorrect debit for "+c.item());
                inv.clearOrCountMatchingItems(stack->stack.is(c.item()),1,inv);
            }
            test.assertTrue(ship.hold.getItem(8).getCount()==4,"Upgrade lost goods");
        }
        test.assertTrue(ship.getEntityData().get(FishingShip.COLOR)==DyeColor.LIGHT_GRAY.getId(),"Upgrade erased chosen sail color");
        test.assertTrue(!menu.clickMenuButton(captain,0),"Repeated final upgrade");
        for (var rig:Ships.Rig.values()) {
            int slot=FishingShip.RIG+rig.ordinal();
            var stack=new ItemStack(rig.item.get());
            test.assertTrue(menu.slots.get(slot).mayPlace(stack),"Installation rejected");
            menu.slots.get(slot).set(stack);
            test.assertTrue(ship.has(rig),"Module inactive");
        }
        test.assertTrue(Math.abs(ship.speedScale()-1.22*1.12)<.00001 && ship.fishingBonus()==23,"Sail / holder bonuses");
        ship.hold.setItem(FishingShip.SOCKET,new ItemStack(RiverCraft.TROPHY_VOID.get()));
        test.assertTrue(Math.abs(ship.rareWeightFactor()-1.08*1.04)<.00001,"Lantern / relic bonuses");
        ship.hold.setItem(FishingShip.SOCKET,new ItemStack(RiverCraft.TROPHY_LAVA.get()));
        ship.hurt(level.damageSources().generic(),25);
        test.assertTrue(ship.getEntityData().get(FishingShip.HULL)==218,"Ash relic protection");
        test.assertTrue(menu.clickMenuButton(captain,1) && ship.anchored(),"Anchor failed to drop");
        double x=ship.getX();
        ship.move(net.minecraft.world.entity.MoverType.SELF,new net.minecraft.world.phys.Vec3(.5,0,0));
        test.assertTrue(ship.getX()==x,"Anchor drift");
        test.assertTrue(menu.clickMenuButton(captain,1) && !ship.anchored(),"Anchor failed to rise");
        var stranger=test.makeMockSurvivalPlayer();
        test.assertTrue(!ship.canManage(stranger),"Unrelated player owns ship");
        ship.getEntityData().set(FishingShip.HULL,72);
        inv.add(new ItemStack(OceanMaterials.RESIN.get()));
        test.assertTrue(menu.clickMenuButton(captain,2) && ship.getEntityData().get(FishingShip.HULL)==112 && inv.countItem(OceanMaterials.RESIN.get())==0,"Repair cost");
        inv.add(new ItemStack(Items.BLUE_DYE));
        test.assertTrue(menu.clickMenuButton(captain,3) && ship.getEntityData().get(FishingShip.COLOR)==DyeColor.BLUE.getId(),"Sail dye");
        captain.setPos(dock.getX()+25,dock.getY(),dock.getZ());
        test.assertTrue(!menu.stillValid(captain),"Remote dock access");
        level.removePlayerImmediately(captain,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        channel.finishAndReleaseAll();ship.discard();test.succeed();
    }}

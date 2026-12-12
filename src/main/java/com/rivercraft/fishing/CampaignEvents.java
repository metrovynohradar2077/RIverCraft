package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Authoritative campaign event handlers, team commands and battle transitions. */
@Mod.EventBusSubscriber(modid=RiverCraft.ID,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class CampaignEvents {
    private static final ResourceLocation OLD_SALVAGE=ForgottenOcean.id("voyage/salvage");
    private static final ResourceLocation VOYAGE_OCEAN=ForgottenOcean.id("voyage/ocean");
    static final String STARTER_TAG="rc_ocean_starter_granted";
    private CampaignEvents(){}

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(OceanMaterials.ocean(player.level())){
            CampaignWorldData.Team team=enterOcean(player);
            sync(player,team);
        }else{
            // Keep campaign progress intact on the server while hiding the HUD outside Forgotten Ocean.
            clearHud(player);
            CampaignJournal.send(player,false);
        }
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(OceanMaterials.ocean(player.level())){
            CampaignWorldData.Team team=enterOcean(player);
            sync(player,team);
        }else{
            clearHud(player);
            CampaignJournal.send(player,false);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){
        if(event.phase!=TickEvent.Phase.END||event.player.level().isClientSide||event.player.tickCount%20!=0
            ||!(event.player instanceof ServerPlayer player))return;
        if(!OceanMaterials.ocean(player.level())){CampaignJournal.send(player,false);return;}
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=enterOcean(player);
        CampaignScenes.ensure(player,team);trackShip(player,data,team);trackBattle(player,data,team);sync(player,team);
    }
    static CampaignWorldData.Team enterOcean(ServerPlayer player){
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.ensureTeam(player);
        if(team.victoryCommitted&&!team.rescueCommitted)team.activeQuest="Q10b";
        else if(team.rescueCommitted&&!team.epilogueSeen)team.activeQuest="Q10c";
        grantStarterKitOnce(player,data,team);
        if(team.questTimes.getOrDefault(team.activeQuest,0L)==0)team.questTimes.put(team.activeQuest,player.serverLevel().getGameTime());
        if(team.activeQuest.equals("Q03a")&&!team.flags.contains("legacy_snapshot")){
            var advancement=player.server.getAdvancements().getAdvancement(OLD_SALVAGE);
            team.legacySalvage=advancement!=null&&player.getAdvancements().getOrStartProgress(advancement).isDone();
            team.flags.add("legacy_snapshot");data.setDirty();
        }
        return team;
    }

    /** Atomically grants all Forgotten Ocean starter items in a single server-side operation on first entry only. */
    static boolean grantStarterKitOnce(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if(data.hasStarter(player.getUUID())||player.getPersistentData().getBoolean(STARTER_TAG)){
            data.markStarterGranted(player.getUUID());
            player.getPersistentData().putBoolean(STARTER_TAG,true);
            return false;
        }
        var oceanAdv=player.server.getAdvancements().getAdvancement(VOYAGE_OCEAN);
        boolean advAlreadyDone=oceanAdv!=null&&player.getAdvancements().getOrStartProgress(oceanAdv).isDone();
        boolean legacyReceived=advAlreadyDone||hasItem(player,CampaignRegistration.JOURNAL.get())
            ||(team.members.size()==1&&data.paid(team,"Q01a","journal"));
        data.markStarterGranted(player.getUUID());
        player.getPersistentData().putBoolean(STARTER_TAG,true);
        if(legacyReceived)return false;
        data.pay(team,"journal");
        data.pay(team,"alma_rod");
        List<ItemStack> starterItems=new ArrayList<>();
        starterItems.add(new ItemStack(CampaignRegistration.JOURNAL.get()));
        if(!hasRod(player))starterItems.add(almaRod());
        boolean overflow=false;
        for(ItemStack stack:starterItems){
            if(!giveSafe(player,stack))overflow=true;
        }
        // Synchronously award voyage/ocean so its tide_port map reward arrives in the exact same tick, never 20 ticks later.
        if(oceanAdv!=null&&!player.getAdvancements().getOrStartProgress(oceanAdv).isDone()){
            player.getAdvancements().award(oceanAdv,"visit");
        }
        player.getInventory().setChanged();
        if(overflow)message(player,"starter_overflow");
        return true;
    }

    private static boolean giveSafe(ServerPlayer player,ItemStack stack){
        if(player.getInventory().add(stack))return true;
        ItemEntity drop=player.drop(stack,false);
        if(drop!=null){
            drop.setNoPickUpDelay();
            drop.setTarget(player.getUUID());
        }
        return false;
    }
    private static boolean hasRod(ServerPlayer player){for(ItemStack stack:player.getInventory().items)if(stack.getItem() instanceof TackleRod)return true;return false;}
    private static ItemStack almaRod(){
        ItemStack rod=new ItemStack(RiverCraft.ROD_FLOAT.get());Gear.set(rod,Gear.Kind.REEL,new ItemStack(RiverCraft.REEL_BASIC.get()));
        Gear.set(rod,Gear.Kind.LINE,new ItemStack(RiverCraft.LINE_MONO.get()));Gear.set(rod,Gear.Kind.HOOK,new ItemStack(RiverCraft.HOOK_SMALL.get()));
        Gear.set(rod,Gear.Kind.BAIT,new ItemStack(RiverCraft.BAIT_WORM.get(),8));return rod;
    }

    public static void fishLanded(ServerPlayer player,FishingHook hook,ItemStack fish){
        if(!OceanMaterials.ocean(player.level()))return;
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=enterOcean(player);
        if(team.activeQuest.equals("Q01a")){complete(player,data,team);}
        if(team.activeQuest.equals("Q03a")){
            CampaignObject lock=CampaignScenes.object(player.serverLevel(),team,"cargo_lock",0);
            if(lock!=null&&hook.distanceToSqr(lock)<24*24){team.substepMask|=8;team.sealedCargoProof=true;message(player,"cargo_hooked");data.setDirty();}
        }
        if(fish.is(ForgottenOcean.SPECTRAL_HERRING.get())&&team.chapterCompleteMask>=2){team.sideMask|=2;data.setDirty();}
    }

    public static void useNpc(ServerPlayer player,CampaignNpc npc){
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.team(player);
        if(team==null||!team.id.equals(npc.teamId())||!team.members.contains(player.getUUID())||player.distanceToSqr(npc)>36)return;
        String q=team.activeQuest,role=npc.role();
        if(role.equals("N_ILARA")){
            if(team.epilogueSeen){dialog(player,"D11a");return;}
            if(q.equals("Q10c")&&team.flags.contains("returned")&&(team.substepMask&1)!=0){
                team.epilogueSeen=true;team.chapterCompleteMask|=1<<9;complete(player,data,team);return;
            }
        }
        if(role.equals("N_ALMA")&&q.equals("Q01b")){
            if((team.substepMask&1)==0){message(player,"shore_post_first");return;}
            complete(player,data,team);return;
        }
        if(role.equals("N_VES")&&q.equals("Q01c")){
            if(!data.paid(team,"Q01c","skiff_order")){
                if(!player.isCreative()&&!hasItem(player,OceanMaterials.PLANKS.get().asItem())){message(player,"need_wood");return;}
                if(!player.isCreative()&&!consume(player,OceanMaterials.PLANKS.get().asItem(),5)){message(player,"need_wood");return;}
                if(data.pay(team,"skiff_order")){give(player,new ItemStack(Ships.KIT.get()));dialog(player,"shore_vesta");}
            }else if(!hasItem(player,Ships.KIT.get())&&data.pay(team,"skiff_recovery"))give(player,new ItemStack(Ships.KIT.get()));
            return;
        }
        if(role.equals("N_LUK")&&q.equals("Q02a")){
            if((team.substepMask&1)==0){message(player,"shore_ledger_first");return;}
            if(data.pay(team,"advance"))give(player,new ItemStack(Items.EMERALD,2));
            complete(player,data,team);return;
        }
        if(role.equals("N_OSIP")&&q.equals("Q02c")){complete(player,data,team);return;}
        if(role.equals("N_LUK")&&q.equals("Q03a")&&team.legacySalvage){team.substepMask=15;team.sealedCargoProof=true;complete(player,data,team,"legacy_copy");return;}
        if(role.equals("N_VES")&&q.equals("Q03c")){
            if(data.pay(team,"cutter_kit")){team.rights=Math.max(team.rights,2);give(player,new ItemStack(Ships.CUTTER.get()));}
            complete(player,data,team);return;
        }
        if(role.equals("N_ROAN")&&q.equals("Q04a")){team.flags.add("training");dialog(player,"roan_training");data.setDirty();return;}
        if(role.equals("N_FERRY")&&q.equals("Q05a")){team.flags.add("sample");team.flags.remove("signal_sequence");dialog(player,"ida_voice");data.setDirty();return;}
        if(role.equals("N_MARA")&&q.equals("Q06a")){dialog(player,"mara_marks");return;}
        if(role.equals("N_YAR")&&(q.equals("Q06b")||q.equals("Q06c")||q.equals("Q09b"))){dialog(player,q.equals("Q09b")?"yar_bowl":"yar_knot");return;}
        if(role.equals("N_MARA")&&q.equals("Q07b")){dialog(player,"mara_watch");return;}
        if(role.equals("N_VES")&&q.equals("Q07c")){
            if(data.pay(team,"wanderer_kit")){team.rights=Math.max(team.rights,3);give(player,new ItemStack(Ships.WANDERER.get()));}
            complete(player,data,team);return;
        }
        if(role.equals("N_OSIP")&&q.equals("Q08a")){complete(player,data,team);return;}
        if(role.equals("N_MARA")&&q.equals("Q09a")){registerPortraits(player,team);dialog(player,"mara_portraits");return;}
    }

    public static void useObject(ServerPlayer player,CampaignObject object){
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.team(player);
        if(team==null||!team.id.equals(object.teamId())||player.distanceToSqr(object)>49||!team.members.contains(player.getUUID()))return;
        String q=team.activeQuest,kind=object.kind();int seq=object.seq();
        if(!sceneMatches(q,kind))return;
        switch(kind){
            case "post"->mask(player,data,team,1,"splinter");case "sign"->mask(player,data,team,1<<(seq+1),"fish_mark");
            case "ship_log"->mask(player,data,team,1,"log");case "key_tag"->mask(player,data,team,2,"tag");
            case "light_echo"->complete(player,data,team);
            case "ladder_mount"->{mask(player,data,team,1<<(seq+1),"mount");check(player,data,team,15);}
            case "guard"->mask(player,data,team,1,"guard");case "lens"->{mask(player,data,team,1<<(seq+1),"lens");}
            case "lower_fire"->mask(player,data,team,8,"lower_fire");case "upper_fire"->mask(player,data,team,16,"upper_fire");
            case "cargo_lock"->{if((team.substepMask&8)!=0)complete(player,data,team);else message(player,"catch_between_posts");}
            case "air_pipe"->mask(player,data,team,1<<seq,"air");case "tube"->mask(player,data,team,8,"tube");
            case "seal"->mask(player,data,team,16,"seal");case "bulkhead"->complete(player,data,team);
            case "mount_ii","mount_iii"->mask(player,data,team,1<<seq,"mounted");
            case "moving_target"->{team.flags.add("target_running");message(player,"target_running");data.setDirty();}
            case "repair_drill"->{team.substepMask|=4;check(player,data,team,7);}
            case "chain"->{team.substepMask|=8;checkBlockade(player,data,team);}
            case "guard_journal"->mask(player,data,team,1,"journal");
            case "sounding"->{mask(player,data,team,1<<(seq+1),"sounding");}
            case "pennant"->{if(seq==2)mask(player,data,team,32,"pennant");}
            case "archive"->complete(player,data,team);
            case "signal_short","signal_long"->signal(player,data,team,kind.equals("signal_short")?"S":"L");
            case "veil_gate"->complete(player,data,team);
            case "veil_mark"->{mask(player,data,team,8,"mark");check(player,data,team,15);}
            case "tide_route"->mask(player,data,team,1<<seq,"tide");case "hose"->mask(player,data,team,1<<(seq+3),"hose");
            case "lamp_parts"->complete(player,data,team);case "dry_test"->mask(player,data,team,64,"dry_test");
            case "water_test"->{mask(player,data,team,128,"water_test");check(player,data,team,255);}
            case "exit"->mask(player,data,team,1,"exit");case "false_beacon"->mask(player,data,team,2,"beacon_off");
            case "hull_check"->mask(player,data,team,4,"hull_checked");
            case "street_level"->mask(player,data,team,1<<seq,"street");case "lift"->complete(player,data,team);
            case "gate_gear"->{mask(player,data,team,1<<(seq+4),"gear");check(player,data,team,63);}
            case "pump"->mask(player,data,team,1<<seq,"pump");case "counterweight"->mask(player,data,team,4,"counterweight");
            case "archive_chain"->{mask(player,data,team,1<<(seq+4),"chain");check(player,data,team,63);}
            case "counterweight_assembly"->mask(player,data,team,1<<seq,"assembly");case "crown_bell"->complete(player,data,team);
            case "bell_mode"->mask(player,data,team,1<<(seq+4),"bell_mode");
            case "crown_sounding"->{if(seq!=1)mask(player,data,team,1<<(seq==0?6:7),"sounding");else message(player,"approximate_sounding");check(player,data,team,255);}
            case "hospital_record"->complete(player,data,team);case "mug_loop"->mask(player,data,team,2,"mug");
            case "token_register"->mask(player,data,team,4,"tokens");case "e07_1"->{mask(player,data,team,8,"e07_1");check(player,data,team,15);}
            case "e07_2"->mask(player,data,team,1,"e07_2");case "e07_3"->mask(player,data,team,2,"e07_3");
            case "pennant_slot"->{
                int selected=(team.watchShips[seq]+2)%5-1;
                team.watchShips[seq]=selected;
                String label=selected<0?"watch.empty":"watch."+CampaignQuest.SHIPS.get(selected);
                showWatchChoice(player,"watch_ship_selected",seq,label);
                data.setDirty();
            }
            case "evidence_slot"->{
                int selected=CampaignQuest.nextWatchEvidence(team.watchEvidence[seq]);
                team.watchEvidence[seq]=selected;
                String label=selected<0?"watch.empty":"object.e07_"+(selected+1);
                showWatchChoice(player,"watch_evidence_selected",seq,label);
                data.setDirty();
            }
            case "watch_restore"->restoreWatch(player,data,team);
            case "target"->{if(team.flags.contains("cannon_training")){team.substepMask|=8;message(player,"gunnery_done");data.setDirty();}}
            case "dock"->{if((team.trialMask&7)==7&&(team.substepMask&15)==15)complete(player,data,team);else message(player,"need_trial");}
            case "signal_glass"->mask(player,data,team,1,"glass");case "boatman_journal"->mask(player,data,team,2,"boatman");
            case "stern_sounding"->mask(player,data,team,1,"sounding");case "channel"->mask(player,data,team,2,"channel");
            case "lure_bell"->bell(player,data,team);
            case "captain_frame"->captainFrame(player,data,team);case "yuna_pin"->mask(player,data,team,16,"yuna_pin");
            case "ilara_scrap"->{mask(player,data,team,32,"ilara_scrap");check(player,data,team,63);}
            case "gallery_table"->gallery(player,data,team,seq);
            case "bell_bowl"->{if(q.equals("Q09b"))complete(player,data,team);else if(q.equals("Q10a"))closeBowl(player,data,team);}
            case "final_marker"->startFinal(player,data,team);
            case "call_buoy"->message(player,"use_bell");
            case "rescue_ladder"->rescue(player,data,team);
            case "return_port"->message(player,"moor_to_return");
            case "memorial_frame"->{team.substepMask|=1;dialog(player,"frame_names");data.setDirty();}
            default->message(player,"inspect");
        }
        if(kind.equals("air_pipe")||kind.equals("tube")||kind.equals("seal"))data.setDirty();
    }
    private static boolean sceneMatches(String q,String kind){
        return switch(q){
            case "Q01b"->kind.equals("post");
            case "Q02a"->kind.equals("ship_log");
            case "Q02b"->kind.equals("light_echo");
            case "Q03a"->kind.equals("cargo_lock");case "Q03b"->kind.equals("bulkhead");
            case "Q04c"->kind.equals("archive");case "Q05a"->kind.equals("veil_gate");case "Q05b"->kind.equals("lamp_parts");
            case "Q06a"->kind.equals("lift");case "Q06c"->kind.equals("crown_bell");case "Q07a"->kind.equals("hospital_record");
            case "Q07b"->List.of("e07_2","e07_3","pennant_slot","evidence_slot","watch_restore").contains(kind);
            case "Q08b"->kind.equals("captain_frame");case "Q09a"->kind.equals("gallery_table");case "Q09b"->kind.equals("bell_bowl");
            case "Q09c"->kind.equals("final_marker");case "Q10a"->kind.equals("bell_bowl");
            case "Q10b"->kind.equals("rescue_ladder");case "Q10c"->List.of("return_port","memorial_frame").contains(kind);
            default->false;};
    }

    private static void signal(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,String signal){
        if(!team.flags.contains("sample")){message(player,"listen_first");return;}
        String sequence=team.flags.stream().filter(f->f.startsWith("seq:")).findFirst().orElse("seq:").substring(4)+signal;
        team.flags.removeIf(f->f.startsWith("seq:"));
        if(sequence.length()<3){team.flags.add("seq:"+sequence);data.setDirty();return;}
        if(team.substepMask==0&&sequence.equals("SSL")){team.substepMask=1;message(player,"wall_echo");}
        else if(team.substepMask==1&&sequence.equals("LSS")){team.substepMask=3;message(player,"living_answer");}
        else message(player,"wrong_signal");data.setDirty();
    }
    private static void showWatchChoice(ServerPlayer player,String message,int slot,String label){
        player.displayClientMessage(Component.translatable(CampaignJournal.PREFIX+"message."+message,
            slot+1,Component.translatable(CampaignJournal.PREFIX+label)),true);
    }

    private static void restoreWatch(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if((team.substepMask&3)!=3){message(player,"need_evidence");return;}
        if(CampaignQuest.validWatch(team.watchShips,team.watchEvidence))complete(player,data,team);
        else message(player,"watch_"+CampaignQuest.watchError(team.watchShips,team.watchEvidence));
    }
    private static void captainFrame(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        registerPortraits(player,team);team.captainSeal=true;team.evidenceMask|=1<<15;team.portraitSeenMask|=1<<15;
        if(!team.legacyCaptainPresented&&data.pay(team,"captain_portrait"))give(player,new ItemStack(RiverCraft.ALT_STORM.get()));
        complete(player,data,team);
    }
    private static void gallery(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,int table){
        if(table<0 || table>=4)return;
        registerPortraits(player,team);
        int base=table*4,slot=0;
        while(slot<4 && team.gallery[base+slot]>=0)slot++;
        if(slot<4){
            int portrait=CampaignQuest.nextGalleryPortrait(table,team.portraitSeenMask,team.gallery);
            if(portrait<0){message(player,"missing_portrait");return;}
            team.gallery[base+slot]=portrait;
        }
        if((team.galleryPlayedMask&(1<<table))==0 && CampaignQuest.validGalleryGroup(table,Arrays.copyOfRange(team.gallery,base,base+4))){
            team.galleryPlayedMask|=1<<table;message(player,"memory_unlocked");dialog(player,"M09_"+CampaignQuest.SHIPS.get(table).substring(3));
        }
        if(team.galleryPlayedMask==15&&team.portraitSeenMask==65535&&team.evidenceMask==65535&&team.captainSeal){
            team.galleryResolved=true;complete(player,data,team);
        }else data.setDirty();
    }
    private static void startFinal(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        FishingShip ship=nearShip(player,team,3);if(ship==null){message(player,"need_tier3");return;}
        if(team.rights<3||!team.galleryResolved||!team.captainSeal){message(player,"final_requirements");return;}
        team.shipId=ship.getUUID();team.returnX=player.getX();team.returnY=player.getY();team.returnZ=player.getZ();
        team.battleRevision++;team.battleAttempt=0;team.battlePhase=0;team.battleTicks=0;complete(player,data,team);
    }
    private static void closeBowl(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if(!team.separationCommitted){team.separationCommitted=true;team.battlePhase=1;team.battleTicks=0;data.flush(player.server);}
        complete(player,data,team);
    }
    private static void rescue(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if(!team.victoryCommitted){message(player,"kraken_alive");return;}
        FishingShip ship=nearShip(player,team,3);if(ship==null||!ship.anchored()){message(player,"anchor_rescue");return;}
        if(!team.rescueCommitted){team.rescueCommitted=true;data.flush(player.server);}
        for(CampaignNpc npc:player.serverLevel().getEntitiesOfClass(CampaignNpc.class,player.getBoundingBox().inflate(40),n->team.id.equals(n.teamId())&&n.role().equals("N_ILARA")))
            npc.moveTo(ship.getX(),ship.getY()+ShipDeck.floor(3),ship.getZ(),ship.getYRot(),0);
        complete(player,data,team);
    }

    private static void trackShip(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        FishingShip ship=player.getVehicle() instanceof FishingShip s?s:FishingShip.fishingPlatform(player);
        if(ship==null)return;
        if(ship.campaignTeam()==null&&(ship.isOwnedBy(player)||ship.getControllingPassenger()==player)){ship.campaignTeam(team.id);team.shipId=ship.getUUID();data.setDirty();}
        if(!team.id.equals(ship.campaignTeam()))return;
        String q=team.activeQuest;
        if(q.equals("Q01c")&&ship.tier()==1){complete(player,data,team);return;}
        checkBlockade(player,data,team);
        if(q.equals("Q08c")&&ship.tier()==3&&ship.distanceToSqr(team.anchorX,ship.getY(),team.anchorZ)>40*40){
            complete(player,data,team);return;
        }
        if(q.equals("Q10c")&&team.rescueCommitted){CampaignObject port=CampaignScenes.object(player.serverLevel(),team,"return_port",0);
            if(port!=null&&ship.distanceToSqr(port)<14*14&&ship.stopped()&&!team.flags.contains("returned")){team.flags.add("returned");dialog(player,"shore_return");data.setDirty();}}
    }
    private static void checkBlockade(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if(!team.activeQuest.equals("Q04b"))return;
        long patrols=player.serverLevel().getEntitiesOfClass(CampaignRaider.class,player.getBoundingBox().inflate(200),r->team.id.equals(r.teamId())&&r.encounter().equals("patrol")).size();
        if(patrols==0)complete(player,data,team);else data.setDirty();
    }
    private static void trackBattle(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        if(!team.activeQuest.equals("Q10b")||team.victoryCommitted)return;
        for(Kraken kraken:player.serverLevel().getEntitiesOfClass(Kraken.class,player.getBoundingBox().inflate(220),k->team.id.equals(k.teamId())))
            team.battlePhase=kraken.phase();
        if(team.battleTicks%20==0)data.setDirty();
    }

    public static void action(ServerPlayer player,int action){
        if(action==5){openJournal(player);return;}
        if(action<0 || action>4)return;
        if(!OceanMaterials.ocean(player.level()))return;
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=enterOcean(player);
        FishingShip ship=player.getVehicle() instanceof FishingShip s&&s.getControllingPassenger()==player?s:null;
        if(ship==null){message(player,"helm_only");return;}
        if(ship.campaignTeam()==null){ship.campaignTeam(team.id);team.shipId=ship.getUUID();}
        else if(!team.id.equals(ship.campaignTeam())){message(player,"helm_only");return;}
        if(action==0)fire(player,data,team,ship);else if(action==1)lamp(player,data,team);else if(action==2)bell(player,data,team);
        else if(action==3)repair(player,data,team,ship);else if(action==4){
            CampaignObject bowl=CampaignScenes.object(player.serverLevel(),team,"bell_bowl",0);
            if(bowl==null||ship.distanceToSqr(bowl)>=20*20)message(player,"bowl_too_far");
            else if(team.activeQuest.equals("Q09b"))complete(player,data,team);
            else if(team.activeQuest.equals("Q10a"))closeBowl(player,data,team);
        }
    }
    private static void fire(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,FishingShip ship){
        long now=player.serverLevel().getGameTime();if(now<team.cooldownUntil){message(player,"cannon_cooldown");return;}
        if(ship.tier()<2||team.rights<2&&!team.activeQuest.equals("Q04a")){message(player,"no_cannon");return;}
        Entity target=nearestTarget(player,team,ship);if(target==null){message(player,"no_target");return;}
        CampaignCannonball ball=new CampaignCannonball(player.serverLevel(),player);
        Vec3 start=ship.position().add(0,ShipDeck.floor(ship.tier())+1,0),direction=target.position().add(0,target.getBbHeight()*.45,0).subtract(start).normalize();
        ball.moveTo(start.x,start.y,start.z,0,0);ball.shoot(direction.x,direction.y,direction.z,2.4F,0);player.serverLevel().addFreshEntity(ball);
        team.cooldownUntil=now+100;team.flags.add("cannon_training");player.serverLevel().playSound(null,BlockPos.containing(start),CampaignRegistration.CANNON.get(),SoundSource.PLAYERS,2,.8f);data.setDirty();
    }
    private static Entity nearestTarget(ServerPlayer player,CampaignWorldData.Team team,FishingShip ship){
        List<Entity> targets=new ArrayList<>();targets.addAll(player.serverLevel().getEntitiesOfClass(Kraken.class,ship.getBoundingBox().inflate(70),k->team.id.equals(k.teamId())));
        targets.addAll(player.serverLevel().getEntitiesOfClass(CampaignRaider.class,ship.getBoundingBox().inflate(70),r->team.id.equals(r.teamId())));
        return targets.stream().min(Comparator.comparingDouble(ship::distanceToSqr)).orElse(null);
    }
    private static void lamp(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        team.lampOn=!team.lampOn;message(player,team.lampOn?"lamp_on":"lamp_off");data.setDirty();
    }
    private static void bell(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        player.serverLevel().playSound(null,player.blockPosition(),CampaignRegistration.BELL.get(),SoundSource.PLAYERS,2,.7f);
    }
    private static void repair(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,FishingShip ship){
        long now=player.serverLevel().getGameTime();if(now<team.cooldownUntil){message(player,"repair_cooldown");return;}
        ship.campaignRepair();team.cooldownUntil=now+60;
        if(team.activeQuest.equals("Q04a")){team.substepMask|=4;check(player,data,team,7);}message(player,"repair_done");data.setDirty();
    }

    public static void raiderDeath(CampaignRaider raider,ServerPlayer player){
        if(raider.level().getServer()==null)return;CampaignWorldData data=CampaignWorldData.get(raider.level().getServer());
        CampaignWorldData.Team team=data.team(raider.teamId());if(team==null)return;
        if(raider.encounter().equals("dummy")&&team.activeQuest.equals("Q04a")){
            ServerPlayer online=player;if(online==null)for(UUID member:team.members){online=raider.level().getServer().getPlayerList().getPlayer(member);if(online!=null)break;}
            if(online!=null)complete(online,data,team);
        }
        if(raider.encounter().equals("krol")&&team.activeQuest.equals("Q05c")){
            ServerPlayer online=player;
            if(online==null)for(UUID member:team.members){online=raider.level().getServer().getPlayerList().getPlayer(member);if(online!=null)break;}
            if(online!=null)complete(online,data,team);
        }
        data.setDirty();
    }
    @SubscribeEvent public static void drownedDeath(LivingDeathEvent event){
        if(!(event.getEntity() instanceof Drowned drowned)||drowned.level().isClientSide)return;
        if(!drowned.getTags().contains("rivercraft_q06b"))return;
        if(!(drowned.getKillCredit() instanceof ServerPlayer player))return;CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.team(player);
        if(team!=null&&team.activeQuest.equals("Q06b")&&drowned.getTags().contains("rivercraft_team:"+team.id)){
            boolean remaining=!player.serverLevel().getEntitiesOfClass(Drowned.class,drowned.getBoundingBox().inflate(200),
                other->other!=drowned&&other.isAlive()&&other.getTags().contains("rivercraft_q06b")
                    &&other.getTags().contains("rivercraft_team:"+team.id)).isEmpty();
            if(!remaining)complete(player,data,team);else data.setDirty();
        }
    }
    public static void krakenDeath(Kraken kraken){
        CampaignWorldData data=CampaignWorldData.get(kraken.level().getServer());CampaignWorldData.Team team=data.team(kraken.teamId());if(team==null||team.victoryCommitted)return;
        team.victoryCommitted=true;team.battlePhase=4;team.activeQuest="Q10b";data.flush(kraken.level().getServer());
        CampaignObject ladder=new CampaignObject(kraken.level(),team.id,"rescue_ladder",0);ladder.moveTo(kraken.getX()+8,kraken.getY()+2,kraken.getZ(),0,0);kraken.level().addFreshEntity(ladder);
        CampaignNpc ilara=new CampaignNpc(kraken.level(),team.id,"N_ILARA");ilara.moveTo(kraken.getX()+10,kraken.getY()+2,kraken.getZ(),0,0);ilara.setNoGravity(true);kraken.level().addFreshEntity(ilara);
        teamMessage(kraken.level().getServer(),team,"victory");for(UUID member:team.members){ServerPlayer p=kraken.level().getServer().getPlayerList().getPlayer(member);if(p!=null)sync(p,team);}
    }

    private static void complete(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team){
        complete(player,data,team,CampaignQuest.completionDialog(team.activeQuest));
    }

    private static void complete(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,String dialog){
        if(player==null)return;String old=team.activeQuest;if(CampaignQuest.index(old)<0)return;
        int chapter=CampaignQuest.chapter(old),letter=CampaignQuest.letter(old);if(letter>=0)team.letterMask|=1<<letter;
        for(int portrait:CampaignQuest.portraits(old)){team.portraitSeenMask|=1<<portrait;team.evidenceMask|=1<<portrait;}
        if(CampaignQuest.index(old)%3==2)team.chapterCompleteMask|=1<<(chapter-1);
        if(old.equals("Q01c"))team.rights=Math.max(team.rights,1);if(old.equals("Q03c"))team.rights=Math.max(team.rights,2);
        if(old.equals("Q07c"))team.rights=Math.max(team.rights,3);if(old.equals("Q10c")){team.epilogueSeen=true;team.activeQuest=CampaignQuest.DONE;}
        else team.activeQuest=CampaignQuest.next(old);
        team.questTimes.put(team.activeQuest,player.serverLevel().getGameTime());team.substepMask=0;team.trialMask=0;team.stateRevision++;
        team.flags.removeIf(f->f.startsWith("seq:"));if(!dialog.isEmpty())dialog(player,dialog);
        if(!CampaignQuest.DONE.equals(team.activeQuest))CampaignScenes.reset(player,team);
        data.setDirty();for(UUID member:team.members){ServerPlayer p=player.server.getPlayerList().getPlayer(member);if(p!=null)sync(p,team);}
    }
    private static void check(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,int required){if((team.substepMask&required)==required)complete(player,data,team);else data.setDirty();}
    private static void mask(ServerPlayer player,CampaignWorldData data,CampaignWorldData.Team team,int mask,String message){team.substepMask|=mask;message(player,message);data.setDirty();}
    private static boolean hasOldTrade(ServerPlayer player){
        var a=player.server.getAdvancements().getAdvancement(ForgottenOcean.id("voyage/port"));return a!=null&&player.getAdvancements().getOrStartProgress(a).isDone();
    }
    @SubscribeEvent public static void trade(TradeWithVillagerEvent event){
        if(event.getEntity() instanceof ServerPlayer player){CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.team(player);
            if(team!=null){team.flags.add("traded");data.setDirty();}}
    }
    public static void registerPortraits(ServerPlayer player,CampaignWorldData.Team team){
        CampaignWorldData data=CampaignWorldData.get(player.server);
        for(ItemStack stack:player.getInventory().items){int p=FishingShip.portrait(stack);if(p<0)continue;
            if(p==15&&!team.captainSeal)team.legacyCaptainPresented=true;else team.portraitSeenMask|=1<<p;}
        for(FishingShip ship:player.serverLevel().getEntitiesOfClass(FishingShip.class,player.getBoundingBox().inflate(12),s->s.canManage(player)))
            for(int i=0;i<16;i++){int p=FishingShip.portrait(ship.hold.getItem(FishingShip.artSlot(i)));if(p<0)continue;
                if(p==15&&!team.captainSeal)team.legacyCaptainPresented=true;else team.portraitSeenMask|=1<<p;}
        data.setDirty();
    }
    public static boolean hasVictory(ServerPlayer player){CampaignWorldData.Team team=CampaignWorldData.get(player.server).team(player);return team!=null&&team.victoryCommitted;}
    public static boolean canDeploy(ServerPlayer player,int tier){
        if(player.isCreative()||tier<=1)return true;CampaignWorldData.Team team=CampaignWorldData.get(player.server).team(player);if(team==null)return false;
        return tier==4?team.victoryCommitted:team.rights>=tier;
    }
    public static UUID shipTeam(FishingShip ship){return ship.campaignTeam();}
    public static void shipLaunched(ServerPlayer player,FishingShip ship){
        if(!OceanMaterials.ocean(player.level()))return;
        CampaignWorldData data=CampaignWorldData.get(player.server);CampaignWorldData.Team team=data.ensureTeam(player);
        if(ship.campaignTeam()==null)ship.campaignTeam(team.id);team.shipId=ship.getUUID();data.setDirty();
        if(team.activeQuest.equals("Q01c")&&ship.tier()==1)complete(player,data,team);
    }
    private static FishingShip nearShip(ServerPlayer player,CampaignWorldData.Team team,int tier){
        for(FishingShip ship:player.serverLevel().getEntitiesOfClass(FishingShip.class,player.getBoundingBox().inflate(22),s->s.tier()==tier&&team.id.equals(s.campaignTeam())))return ship;return null;
    }
    public static boolean tryCraftCorsair(ServerPlayer player){
        if(!hasVictory(player))return false;
        List<Item> items=List.of(OceanMaterials.DROWNED_GOLD.get(),OceanMaterials.STORM_SALT.get(),OceanMaterials.SIREN_SILK.get(),
            OceanMaterials.INGOT.get(),OceanMaterials.INGOT.get(),Ships.WANDERER.get(),OceanMaterials.LEVIATHAN_BONE.get(),
            OceanMaterials.LEVIATHAN_BONE.get(),OceanMaterials.HEART.get());
        Map<Item,Integer> required=new LinkedHashMap<>();for(Item item:items)required.merge(item,1,Integer::sum);
        if(!player.isCreative())for(var entry:required.entrySet())if(!hasItem(player,entry.getKey(),entry.getValue()))return false;
        if(!player.isCreative())for(var entry:required.entrySet())consume(player,entry.getKey(),entry.getValue());
        give(player,new ItemStack(Ships.CORSAIR.get()));message(player,"corsair_crafted");return true;
    }
    private static boolean hasItem(ServerPlayer player,Item item){return hasItem(player,item,1);}
    private static boolean hasItem(ServerPlayer player,Item item,int count){
        int found=0;for(ItemStack stack:player.getInventory().items)if(stack.is(item))found+=stack.getCount();return found>=count;
    }
    private static boolean consume(ServerPlayer player,Item item,int count){
        int found=0;for(ItemStack stack:player.getInventory().items)if(stack.is(item))found+=stack.getCount();if(found<count)return false;
        for(ItemStack stack:player.getInventory().items)if(stack.is(item)){int n=Math.min(count,stack.getCount());stack.shrink(n);count-=n;if(count==0)break;}
        player.getInventory().setChanged();return true;
    }
    private static void give(ServerPlayer player,ItemStack stack){if(!player.getInventory().add(stack))player.drop(stack,false);}
    public static void openJournal(ServerPlayer player){
        CampaignJournal.send(player,true);
    }
    private static void sync(ServerPlayer player,CampaignWorldData.Team team){
        FishingNetwork.sendCampaign(player,team.activeQuest,team.battlePhase,Math.max(0,(int)(team.cooldownUntil-player.serverLevel().getGameTime())),team.lampOn,team.victoryCommitted,team.rescueCommitted);
        CampaignJournal.send(player,false);
    }
    private static void clearHud(ServerPlayer player){
        FishingNetwork.sendCampaign(player,"",0,0,false,false,false);
    }
    private static void message(ServerPlayer player,String key){if(player!=null)player.displayClientMessage(Component.translatable("campaign.rivercraft.message."+key),true);}
    private static void dialog(ServerPlayer player,String key){
        if(player==null)return;
        CampaignJournal.witness(CampaignWorldData.get(player.server),player,key);
        player.sendSystemMessage(Component.literal("✦ ").withStyle(net.minecraft.ChatFormatting.GOLD)
            .append(Component.translatable("campaign.rivercraft.dialog."+key).withStyle(net.minecraft.ChatFormatting.WHITE)));
    }
    private static void teamMessage(net.minecraft.server.MinecraftServer server,CampaignWorldData.Team team,String key){for(UUID member:team.members){ServerPlayer p=server.getPlayerList().getPlayer(member);if(p!=null)message(p,key);}}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        var root=Commands.literal("campaign").requires(s->true)
            .then(Commands.literal("status").executes(c->{if(c.getSource().getPlayer()!=null)openJournal(c.getSource().getPlayer());return 1;}))
            .then(Commands.literal("journal").executes(c->{if(c.getSource().getPlayer()!=null)openJournal(c.getSource().getPlayer());return 1;}))
            .then(Commands.literal("register").executes(c->{ServerPlayer p=c.getSource().getPlayer();if(p!=null){CampaignWorldData d=CampaignWorldData.get(p.server);CampaignWorldData.Team t=d.team(p);if(t==null&&!OceanMaterials.ocean(p.level())){message(p,"ocean_campaign_only");return 1;}if(t==null)t=enterOcean(p);registerPortraits(p,t);message(p,"registered");}return 1;}))
            .then(Commands.literal("accept").executes(c->{ServerPlayer p=c.getSource().getPlayer();if(p!=null){String error=CampaignWorldData.get(p.server).accept(p);message(p,error.isEmpty()?"joined":error);}return 1;}))
            .then(Commands.literal("leave").executes(c->{ServerPlayer p=c.getSource().getPlayer();if(p!=null){CampaignWorldData.get(p.server).leave(p);message(p,"left");}return 1;}))
            .then(Commands.literal("invite").then(Commands.argument("player",EntityArgument.player()).executes(c->{ServerPlayer p=c.getSource().getPlayer();if(p!=null){String error=CampaignWorldData.get(p.server).invite(p,EntityArgument.getPlayer(c,"player"));message(p,error.isEmpty()?"invited":error);}return 1;})));
        event.getDispatcher().register(root);
    }
}

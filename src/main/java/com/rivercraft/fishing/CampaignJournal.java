package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Read-only journal projection. Only the tracking preference and witnessed dialogue IDs are written here. */
final class CampaignJournal {
    static final String PREFIX="campaign.rivercraft.";
    static final List<String> DIALOGS=List.of("L01","D01","D02","D03","D04","D05","D06","D07","D08","D09","D10",
        "D11a","D11b","D11c","M09_HEATH","M09_ROOK","M09_GULL","M09_NEREIDA","CALL1","CALL2","CALL3","CALL4",
        "legacy_copy","sealed_cargo","rescue","shore_vesta","shore_luk","shore_launch","shore_light",
        "wreck_tube","vesta_cutter","roan_training","roan_hit",
        "raid_open","raid_signals","ida_voice","veil_pass",
        "rena_lamp","krol_defeat","mara_marks","crown_lift",
        "yar_knot","archive_quiet","crown_bell","ward_list",
        "mara_watch","watch_restored","vesta_wanderer","osip_relief",
        "captain_stitch","water_signals","mara_portraits","gallery_whole",
        "yar_bowl","bowl_ready","last_buoy","ilara_releases",
        "shore_return","frame_names","bread_for_sael");
    private static final Map<ServerPlayer,Snapshot> SENT=new WeakHashMap<>();

    record Place(int city,int x,int z) {}
    record Snapshot(UUID team,int completed,boolean tracking,int current,int total,int letters,int portraits,int evidence,
                    List<Integer> dialogs,List<Place> places) {
        static final Snapshot EMPTY=new Snapshot(null,0,false,0,1,0,0,0,List.of(),List.of());
        boolean started(){return team!=null;}
        boolean active(int quest){return started() && quest==completed && quest<CampaignQuest.ORDER.size();}
        boolean known(int quest){return started() && quest>=0 && quest<CampaignQuest.ORDER.size() && quest<=completed;}
        int active(){return active(completed)?completed:-1;}
        int tracked(){return tracking?active():-1;}
        Place place(int city){return places.stream().filter(place->place.city()==city).findFirst().orElse(null);}

        void write(FriendlyByteBuf buf){
            buf.writeBoolean(started());
            if(!started())return;
            buf.writeUUID(team);
            buf.writeByte(completed);
            buf.writeBoolean(tracking);
            buf.writeByte(current);
            buf.writeByte(total);
            buf.writeByte(letters);
            buf.writeShort(portraits);
            buf.writeShort(evidence);
            buf.writeByte(dialogs.size());
            for(int id:dialogs)buf.writeByte(id);
            buf.writeByte(places.size());
            for(var place:places){
                buf.writeByte(place.city());buf.writeInt(place.x());buf.writeInt(place.z());
            }
        }

        static Snapshot read(FriendlyByteBuf buf){
            if(!buf.readBoolean())return EMPTY;
            UUID team=buf.readUUID();
            int completed=buf.readUnsignedByte();
            boolean tracking=buf.readBoolean();
            int current=buf.readUnsignedByte(),total=buf.readUnsignedByte(),letters=buf.readUnsignedByte();
            int portraits=buf.readUnsignedShort(),evidence=buf.readUnsignedShort();
            int count=buf.readUnsignedByte();
            if(count>DIALOGS.size() || completed>CampaignQuest.ORDER.size() || total<1 || current>total)
                throw new IllegalArgumentException("Invalid journal progress");
            var dialogs=new ArrayList<Integer>(count);
            for(int i=0;i<count;i++){
                int id=buf.readUnsignedByte();
                if(id>=DIALOGS.size())throw new IllegalArgumentException("Invalid journal dialogue");
                dialogs.add(id);
            }
            count=buf.readUnsignedByte();
            if(count>CampaignQuest.CITIES.size())throw new IllegalArgumentException("Invalid journal destinations");
            var places=new ArrayList<Place>(count);
            for(int i=0;i<count;i++){
                int id=buf.readUnsignedByte();
                if(id>=CampaignQuest.CITIES.size())throw new IllegalArgumentException("Invalid journal destination");
                places.add(new Place(id,buf.readInt(),buf.readInt()));
            }
            return new Snapshot(team,completed,tracking,current,total,letters,portraits,evidence,List.copyOf(dialogs),List.copyOf(places));
        }
    }

    private CampaignJournal(){}

    static Component text(String key,Object... args){return Component.translatable(PREFIX+"adventure."+key,args);}
    static Component quest(int index,String field){
        return Component.translatable(PREFIX+CampaignQuest.ORDER.get(index).toLowerCase(Locale.ROOT)+"."+field);
    }
    static Component city(int index){return Component.translatable(PREFIX+"city."+index);}
    static Component letter(int index,String field){
        return Component.translatable(PREFIX+"l0"+(index+1)+"."+field);
    }
    static Component dialog(int index){return Component.translatable(PREFIX+"dialog."+DIALOGS.get(index));}

    static int total(int index){
        return switch(CampaignQuest.ORDER.get(index)){
            case "Q01b","Q01c","Q02a","Q03a","Q10b"->2;
            case "Q07b","Q10c"->3;
            case "Q09a"->4;
            default->1;
        };
    }

    static Snapshot snapshot(CampaignWorldData data,ServerPlayer player){
        return snapshot(data,data.team(player),player.getUUID());
    }

    static Snapshot snapshot(CampaignWorldData data,CampaignWorldData.Team team,UUID player){
        if(team==null)return Snapshot.EMPTY;
        int active=CampaignQuest.index(team.activeQuest);
        int completed=CampaignQuest.DONE.equals(team.activeQuest)?CampaignQuest.ORDER.size():Math.max(0,active);
        int total=active<0?1:total(active);
        int progress=switch(team.activeQuest){
            case "Q01b","Q02a"->team.substepMask&1;
            case "Q01c"->data.paid(team,"Q01c","skiff_order")?1:0;
            case "Q03a"->(team.substepMask&8)!=0?1:0;
            case "Q07b"->Integer.bitCount(team.substepMask&3);
            case "Q09a"->Integer.bitCount(team.galleryPlayedMask&15);
            case "Q10b"->team.victoryCommitted?1:0;
            case "Q10c"->(team.flags.contains("returned")?1:0)+Integer.bitCount(team.substepMask&1);
            case CampaignQuest.DONE->1;
            default->0;
        };
        var entries=new LinkedHashSet<>(team.journalDialogs.getOrDefault(player,Set.of()));
        // These memories were already explicitly unlocked in older saves.
        for(int i=0;i<4;i++)if((team.galleryPlayedMask&(1<<i))!=0)
            entries.add("M09_"+CampaignQuest.SHIPS.get(i).substring(3));
        // A few original chat entries combine several scenes. Keep their later passages out
        // of the archive until those scenes have also been reached.
        var dialogs=entries.stream().filter(id->dialogVisible(id,completed)).map(DIALOGS::indexOf).filter(id->id>=0).toList();
        var places=new ArrayList<Place>();
        for(int i=0;i<CampaignQuest.CITIES.size();i++){
            int city=i;
            if(CampaignQuest.ORDER.subList(0,Math.min(completed+1,CampaignQuest.ORDER.size())).stream()
                .noneMatch(quest->CampaignQuest.cityIndex(quest)==city))continue;
            var location=CampaignCities.journalPlace(team,city);
            if(location!=null)places.add(location);
        }
        return new Snapshot(team.id,completed,data.journalTracking(player),progress,total,team.letterMask&127,
            team.portraitSeenMask&65535,team.evidenceMask&65535,dialogs,List.copyOf(places));
    }

    private static boolean dialogVisible(String id,int completed){
        return completed>=switch(id){
            case "D03"->12;
            case "D04"->15;
            case "D05"->18;
            case "D06"->20;
            case "D07"->22;
            case "D08"->24;
            case "D09"->27;
            case "D10"->30;
            default->0;
        };
    }

    static void send(ServerPlayer player,boolean open){
        var snapshot=snapshot(CampaignWorldData.get(player.server),player);
        if(open || !snapshot.equals(SENT.get(player))){
            SENT.put(player,snapshot);
            FishingNetwork.sendJournal(player,snapshot,open);
        }
    }

    static boolean track(CampaignWorldData data,ServerPlayer player,String quest,boolean enabled){
        var team=data.team(player);
        if(team==null || CampaignQuest.index(quest)<0 || !team.activeQuest.equals(quest))return false;
        data.journalTracking(player.getUUID(),enabled);
        return true;
    }

    static void witness(CampaignWorldData data,ServerPlayer player,String id){
        var team=data.team(player);
        if(team!=null && DIALOGS.contains(id)
            && team.journalDialogs.computeIfAbsent(player.getUUID(),ignored->new LinkedHashSet<>()).add(id))data.setDirty();
    }

    static Component notice(Snapshot previous,Snapshot now){
        if(!now.started() || !now.team().equals(previous.team()) || now.completed()<=previous.completed())return null;
        var completed=Component.translatable(PREFIX+"adventure.notice.completed",quest(now.completed()-1,"title"));
        if(now.active()>=0 && now.completed()/3>previous.completed()/3)
            return completed.append(Component.literal("  ◆  ").withStyle(ChatFormatting.DARK_GRAY))
                .append(text("notice.chapter",now.completed()/3+1));
        return completed;
    }
}

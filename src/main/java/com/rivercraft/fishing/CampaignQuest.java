package com.rivercraft.fishing;

import java.util.List;
import java.util.Map;

/** Stable campaign identifiers and puzzle invariants. This class deliberately has no Forge dependencies. */
public final class CampaignQuest {
    public static final List<String> ORDER = List.of(
        "Q01a","Q01b","Q01c","Q02a","Q02b","Q02c","Q03a","Q03b","Q03c",
        "Q04a","Q04b","Q04c","Q05a","Q05b","Q05c","Q06a","Q06b","Q06c",
        "Q07a","Q07b","Q07c","Q08a","Q08b","Q08c","Q09a","Q09b","Q09c",
        "Q10a","Q10b","Q10c");
    public static final String DONE="DONE";
    public static final List<String> SHIPS=List.of("SH_HEATH","SH_ROOK","SH_GULL","SH_NEREIDA");
    public static final Map<String,List<Integer>> GALLERY=Map.of(
        "SH_HEATH",List.of(0,2,5,12), "SH_ROOK",List.of(3,4,8,13),
        "SH_GULL",List.of(1,7,9,14), "SH_NEREIDA",List.of(6,10,11,15));
    public static final List<String> CHAPTERS=List.of("C01","C02","C03","C04","C05","C06","C07","C08","C09","C10");
    public static final List<String> CITIES=List.of("LOC_PORT","LOC_LIGHT","LOC_WRECK","LOC_GLASS","LOC_VEIL","LOC_CROWN","LOC_SUNK");
    private CampaignQuest(){}

    public static int index(String id){return ORDER.indexOf(id);}
    public static String next(String id){int i=index(id);return i<0||i+1>=ORDER.size()?DONE:ORDER.get(i+1);}
    public static int chapter(String id){int i=index(id);return i<0?10:i/3+1;}
    /** The scene witnessed when this particular quest finishes. */
    static String completionDialog(String id){
        return switch(id){
            case "Q01a" -> "L01";
            case "Q01b" -> "D01";
            case "Q01c" -> "shore_launch";
            case "Q02a" -> "shore_luk";
            case "Q02b" -> "shore_light";
            case "Q02c" -> "D02";
            case "Q03a" -> "sealed_cargo";
            case "Q03b" -> "wreck_tube";
            case "Q03c" -> "vesta_cutter";
            case "Q04a" -> "roan_hit";
            case "Q04b" -> "raid_open";
            case "Q04c" -> "raid_signals";
            case "Q05a" -> "veil_pass";
            case "Q05b" -> "rena_lamp";
            case "Q05c" -> "krol_defeat";
            case "Q06a" -> "crown_lift";
            case "Q06b" -> "archive_quiet";
            case "Q06c" -> "crown_bell";
            case "Q07a" -> "ward_list";
            case "Q07b" -> "watch_restored";
            case "Q07c" -> "vesta_wanderer";
            case "Q08a" -> "osip_relief";
            case "Q08b" -> "captain_stitch";
            case "Q08c" -> "water_signals";
            case "Q09a" -> "gallery_whole";
            case "Q09b" -> "bowl_ready";
            case "Q09c" -> "last_buoy";
            case "Q10a" -> "ilara_releases";
            case "Q10b" -> "rescue";
            case "Q10c" -> "bread_for_sael";
            default -> "";
        };
    }

    public static int cityIndex(String id){
        return switch(id){
            case "Q02b","Q02c","Q08a"->1;
            case "Q03a","Q03b","Q08b"->2;
            case "Q04a","Q04b"->3;
            case "Q05a","Q05b","Q05c"->4;
            case "Q06a","Q06b","Q06c","Q09a","Q09b"->5;
            case "Q07a","Q07b","Q08c","Q09c","Q10a","Q10b"->6;
            default->0;
        };
    }
    public static int letter(String id){
        return switch(id){case "Q01a"->0;case "Q02c"->1;case "Q03b"->2;case "Q04c"->3;
            case "Q05c"->4;case "Q06c"->5;case "Q08b"->6;default->-1;};
    }
    public static int[] portraits(String id){
        return switch(id){
            case "Q01b"->new int[]{6};case "Q02c"->new int[]{11};case "Q03b"->new int[]{10};
            case "Q04c"->new int[]{3,4,8,13};case "Q05c"->new int[]{1,7,9};
            case "Q06c"->new int[]{5,14};case "Q07b"->new int[]{0,2,12};case "Q08b"->new int[]{15};
            default->new int[0];};
    }
    public static boolean validWatch(int[] ships,int[] evidence){
        if(ships.length!=4||evidence.length!=3)return false;
        for(int i=0;i<4;i++){if(ships[i]!=i)return false;}
        for(int i=0;i<3;i++)if(evidence[i]!=i)return false;
        return true;
    }
    public static String watchError(int[] ships,int[] evidence){
        if(ships.length!=4||evidence.length!=3)return "incomplete";
        if(ships[0]!=0||ships[1]!=1||evidence[0]!=0)return "tow";
        if(ships[2]!=2||evidence[1]!=1)return "gull";
        if(ships[3]!=3||evidence[2]!=2)return "nereida";
        return "";
    }
    /** A portrait may occur only once, and only in its own crew table. */
    public static boolean validGalleryAssignment(int tableIndex,int[] table,int portrait){
        if(tableIndex<0||tableIndex>=4||table.length!=4||portrait<0||portrait>15)return false;
        for(int value:table)if(value==portrait)return false;
        return GALLERY.get(SHIPS.get(tableIndex)).contains(portrait);
    }
    /** Cycle through every evidence choice; -1 is the empty slot in the saved puzzle. */
    static int nextWatchEvidence(int selected){return (selected+2)%4-1;}

    static int nextGalleryPortrait(int table,int owned,int[] gallery){
        if(table<0 || table>=SHIPS.size() || gallery.length!=16)return -1;
        for(int p:GALLERY.get(SHIPS.get(table))){
            if((owned&(1<<p))==0)continue;
            boolean displayed=false;
            for(int other:gallery)if(other==p){displayed=true;break;}
            if(!displayed)return p;
        }
        return -1;
    }
    public static boolean validGalleryGroup(int table,int[] portraits){
        if(table<0||table>=4||portraits.length!=4)return false;
        var expected=GALLERY.get(SHIPS.get(table));
        int mask=0;for(int p:portraits){if(!expected.contains(p)||(mask&(1<<p))!=0)return false;mask|=1<<p;}
        return true;
    }
    public static int galleryMask(int[] table){int mask=0;for(int p:table)if(p>=0&&p<16)mask|=1<<p;return mask;}
    public static int letterMask(int chapter){int mask=0;for(String id:ORDER){if(CampaignQuest.chapter(id)<=chapter){int l=letter(id);if(l>=0)mask|=1<<l;}}return mask;}
}

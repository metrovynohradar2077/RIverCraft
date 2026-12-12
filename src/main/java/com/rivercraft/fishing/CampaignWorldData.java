package com.rivercraft.fishing;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Canonical server-side campaign storage. All teams live in the overworld SavedData store. */
public final class CampaignWorldData extends SavedData {
    private static final String NAME="rivercraft_campaign";
    public static final int SCHEMA=1;
    private final Map<UUID,Team> teams=new HashMap<>();
    private final Map<UUID,UUID> membership=new HashMap<>();
    private final Map<UUID,Invite> invites=new HashMap<>();
    final Map<Long,net.minecraft.core.BlockPos> oldPierPosts=new HashMap<>();
    /** Physical city sites are shared by teams using the same ocean entrance; quest flags remain per-team. */
    private final Set<String> citySites=new HashSet<>();
    private final Set<String> paidEffects=new HashSet<>();
    private final Set<UUID> starterGranted=new HashSet<>();
    private final Set<UUID> journalMuted=new HashSet<>();

    public static CampaignWorldData get(MinecraftServer server){
        return server.overworld().getDataStorage().computeIfAbsent(CampaignWorldData::load,CampaignWorldData::new,NAME);
    }
    public static CampaignWorldData load(CompoundTag tag){
        CampaignWorldData data=new CampaignWorldData();
        for(Tag raw:tag.getList("OldPiers",Tag.TAG_COMPOUND)){
            CompoundTag site=(CompoundTag)raw;
            if(site.contains("Home",Tag.TAG_LONG) && site.contains("Post",Tag.TAG_LONG))
                data.oldPierPosts.put(site.getLong("Home"),net.minecraft.core.BlockPos.of(site.getLong("Post")));
        }
        for(Tag raw:tag.getList("CitySites",Tag.TAG_STRING))data.citySites.add(raw.getAsString());
        for(Tag raw:tag.getList("Teams",Tag.TAG_COMPOUND)){
            Team team=Team.read((CompoundTag)raw);data.teams.put(team.id,team);
            for(UUID member:team.members)data.membership.put(member,team.id);
        }
        for(Tag raw:tag.getList("Invites",Tag.TAG_COMPOUND)){
            CompoundTag n=(CompoundTag)raw;Invite invite=new Invite(n.getUUID("Player"),n.getUUID("Team"),n.getLong("Expires"));
            data.invites.put(invite.player,invite);
        }
        for(Tag raw:tag.getList("Effects",Tag.TAG_STRING))data.paidEffects.add(raw.getAsString());
        for(Tag raw:tag.getList("StarterGranted",Tag.TAG_COMPOUND)){
            CompoundTag n=(CompoundTag)raw;if(n.hasUUID("Id"))data.starterGranted.add(n.getUUID("Id"));
        }
        for(Tag raw:tag.getList("JournalMuted",Tag.TAG_INT_ARRAY))
            if(((IntArrayTag)raw).size()==4)data.journalMuted.add(NbtUtils.loadUUID(raw));
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag){
        tag.putInt("SchemaVersion",SCHEMA);
        ListTag piers=new ListTag();
        oldPierPosts.forEach((home,post)->{
            CompoundTag site=new CompoundTag();site.putLong("Home",home);site.putLong("Post",post.asLong());piers.add(site);
        });
        tag.put("OldPiers",piers);
        ListTag sites=new ListTag();for(String site:citySites)sites.add(StringTag.valueOf(site));tag.put("CitySites",sites);
        ListTag teamList=new ListTag();for(Team team:teams.values())teamList.add(team.write());tag.put("Teams",teamList);
        ListTag inviteList=new ListTag();for(Invite invite:invites.values()){
            CompoundTag n=new CompoundTag();n.putUUID("Player",invite.player);n.putUUID("Team",invite.team);n.putLong("Expires",invite.expires);inviteList.add(n);
        }tag.put("Invites",inviteList);
        ListTag effects=new ListTag();for(String effect:paidEffects)effects.add(StringTag.valueOf(effect));tag.put("Effects",effects);
        ListTag starters=new ListTag();for(UUID id:starterGranted){
            CompoundTag n=new CompoundTag();n.putUUID("Id",id);starters.add(n);
        }tag.put("StarterGranted",starters);
        ListTag muted=new ListTag();
        for(UUID id:journalMuted)muted.add(NbtUtils.createUUID(id));
        tag.put("JournalMuted",muted);
        return tag;
    }
    public void flush(MinecraftServer server){setDirty();server.overworld().getDataStorage().save();}

    public Team team(ServerPlayer player){UUID id=membership.get(player.getUUID());return id==null?null:teams.get(id);}
    public Team team(UUID id){return teams.get(id);}
    public Collection<Team> teams(){return Collections.unmodifiableCollection(teams.values());}
    public Team ensureTeam(ServerPlayer player){
        Team existing=team(player);if(existing!=null)return existing;
        Team team=new Team(UUID.randomUUID(),player.getUUID());
        team.anchorX=player.getX();team.anchorY=player.getY();team.anchorZ=player.getZ();
        teams.put(team.id,team);membership.put(player.getUUID(),team.id);setDirty();return team;
    }
    public String invite(ServerPlayer leader,ServerPlayer invited){
        Team team=team(leader);if(team==null||!team.leader.equals(leader.getUUID()))return "not_leader";
        if(team.battleLocked())return "battle";
        if(team.members.size()>=4)return "full";
        if(team.members.contains(invited.getUUID()))return "already";
        Team other=team(invited);if(other!=null&&other.battleLocked())return "battle";
        invites.put(invited.getUUID(),new Invite(invited.getUUID(),team.id,leader.serverLevel().getGameTime()+6000));setDirty();return "";
    }
    public String accept(ServerPlayer player){
        Invite invite=invites.get(player.getUUID());if(invite==null)return "no_invite";
        if(invite.expires<player.serverLevel().getGameTime()){invites.remove(player.getUUID());setDirty();return "expired";}
        Team destination=teams.get(invite.team);if(destination==null)return "no_invite";
        if(destination.battleLocked())return "battle";
        if(destination.members.size()>=4)return "full";
        Team previous=team(player);
        if(previous!=null&&previous.battleLocked())return "battle";
        if(previous!=null&&previous.id.equals(destination.id)){invites.remove(player.getUUID());setDirty();return "";}
        // Validate first, then atomically move membership. No half-accepted invite is possible.
        if(previous!=null){previous.members.remove(player.getUUID());if(previous.leader.equals(player.getUUID()))
            previous.leader=previous.members.isEmpty()?new UUID(0,0):previous.members.iterator().next();}
        destination.members.add(player.getUUID());destination.rosterRevision++;
        membership.put(player.getUUID(),destination.id);invites.remove(player.getUUID());setDirty();return "";
    }
    public void leave(ServerPlayer player){
        Team team=team(player);if(team==null||team.battleLocked())return;
        team.members.remove(player.getUUID());membership.remove(player.getUUID());
        if(team.leader.equals(player.getUUID()))team.leader=team.members.isEmpty()?new UUID(0,0):team.members.iterator().next();
        team.rosterRevision++;setDirty();
    }
    public boolean pay(Team team,String effect){
        String key=team.id+":"+team.activeQuest+":"+effect;if(!paidEffects.add(key))return false;setDirty();return true;
    }
    public boolean paid(Team team,String quest,String effect){return paidEffects.contains(team.id+":"+quest+":"+effect);}
    public boolean hasStarter(UUID playerId){return starterGranted.contains(playerId);}
    boolean journalTracking(UUID id){return !journalMuted.contains(id);}
    void journalTracking(UUID id,boolean enabled){
        if(enabled?journalMuted.remove(id):journalMuted.add(id))setDirty();
    }
    public boolean markStarterGranted(UUID playerId){if(!starterGranted.add(playerId))return false;setDirty();return true;}
    boolean hasCitySiteFlag(Team team,int city,String kind){return citySites.contains(citySiteKey(team,city,kind));}
    boolean markCitySiteFlag(Team team,int city,String kind){
        if(!citySites.add(citySiteKey(team,city,kind)))return false;
        setDirty();return true;
    }
    private static String citySiteKey(Team team,int city,String kind){
        return kind+":"+Math.round(team.homeX)+":"+Math.round(team.homeZ)+":"+city;
    }

    public Team ensureTeamAt(ServerPlayer player,double x,double y,double z){
        Team existing=team(player);if(existing!=null)return existing;
        Team team=new Team(UUID.randomUUID(),player.getUUID());
        team.anchorX=x;team.anchorY=y;team.anchorZ=z;
        teams.put(team.id,team);membership.put(player.getUUID(),team.id);setDirty();return team;
    }

    public static final class Invite{
        final UUID player,team;final long expires;
        Invite(UUID player,UUID team,long expires){this.player=player;this.team=team;this.expires=expires;}
    }
    public static final class Team{
        public UUID id,leader;
        public final Set<UUID> members=new LinkedHashSet<>();
        public int rosterRevision,stateRevision;
        public String activeQuest="Q01a";
        public int substepMask,chapterCompleteMask,letterMask,portraitSeenMask,evidenceMask,sideMask;
        public boolean captainSeal,legacyCaptainPresented,sealedCargoProof,legacySalvage;
        public int rights=1;
        public UUID shipId;
        public double anchorX,anchorY,anchorZ,returnX,returnY,returnZ;
        public double homeX,homeY,homeZ;
        public int sceneRevision,battleAttempt,battleRevision,battlePhase,battleCounter,battleTicks;
        public long cooldownUntil,offlineSince;
        public boolean separationCommitted,victoryCommitted,rescueCommitted,epilogueSeen;
        public boolean lampOn,bellCalibrated,galleryResolved;
        public int signalMask,trialMask;
        public int[] watchShips={-1,-1,-1,-1},watchEvidence={-1,-1,-1};
        public int[] gallery={-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1};
        public int galleryPlayedMask;
        public final Map<String,Long> questTimes=new HashMap<>();
        public final Set<String> flags=new HashSet<>();
        final Map<UUID,Set<String>> journalDialogs=new HashMap<>();

        boolean battleLocked(){return !victoryCommitted&&(activeQuest.equals("Q10a")||activeQuest.equals("Q10b"));}
        Team(UUID id,UUID leader){this.id=id;this.leader=leader;members.add(leader);questTimes.put(activeQuest,0L);}
        CompoundTag write(){
            CompoundTag n=new CompoundTag();n.putUUID("Id",id);n.putUUID("Leader",leader);
            ListTag roster=new ListTag();for(UUID member:members){CompoundTag m=new CompoundTag();m.putUUID("Id",member);roster.add(m);}n.put("Members",roster);
            n.putInt("RosterRevision",rosterRevision);n.putInt("StateRevision",stateRevision);n.putString("ActiveQuest",activeQuest);
            n.putInt("SubstepMask",substepMask);n.putInt("ChapterCompleteMask",chapterCompleteMask);n.putInt("LetterMask",letterMask);
            n.putInt("PortraitSeenMask",portraitSeenMask);n.putInt("EvidenceMask",evidenceMask);n.putInt("SideMask",sideMask);
            n.putBoolean("CaptainSeal",captainSeal);n.putBoolean("LegacyCaptainPresented",legacyCaptainPresented);
            n.putBoolean("SealedCargoProof",sealedCargoProof);n.putBoolean("LegacySalvage",legacySalvage);n.putInt("Rights",rights);
            if(shipId!=null)n.putUUID("ShipId",shipId);
            n.putDouble("AnchorX",anchorX);n.putDouble("AnchorY",anchorY);n.putDouble("AnchorZ",anchorZ);
            n.putDouble("HomeX",homeX);n.putDouble("HomeY",homeY);n.putDouble("HomeZ",homeZ);
            n.putDouble("ReturnX",returnX);n.putDouble("ReturnY",returnY);n.putDouble("ReturnZ",returnZ);
            n.putInt("SceneRevision",sceneRevision);n.putInt("BattleAttempt",battleAttempt);n.putInt("BattleRevision",battleRevision);
            n.putInt("BattlePhase",battlePhase);n.putInt("BattleCounter",battleCounter);n.putInt("BattleTicks",battleTicks);
            n.putLong("CooldownUntil",cooldownUntil);n.putLong("OfflineSince",offlineSince);
            n.putBoolean("SeparationCommitted",separationCommitted);n.putBoolean("VictoryCommitted",victoryCommitted);
            n.putBoolean("RescueCommitted",rescueCommitted);n.putBoolean("EpilogueSeen",epilogueSeen);
            n.putBoolean("LampOn",lampOn);n.putBoolean("BellCalibrated",bellCalibrated);n.putBoolean("GalleryResolved",galleryResolved);
            n.putInt("SignalMask",signalMask);n.putInt("TrialMask",trialMask);n.putIntArray("WatchShips",watchShips);
            n.putIntArray("WatchEvidence",watchEvidence);n.putIntArray("Gallery",gallery);n.putInt("GalleryPlayedMask",galleryPlayedMask);
            CompoundTag times=new CompoundTag();for(var e:questTimes.entrySet())times.putLong(e.getKey(),e.getValue());n.put("QuestTimes",times);
            ListTag flagList=new ListTag();for(String flag:flags)flagList.add(StringTag.valueOf(flag));n.put("Flags",flagList);
            ListTag history=new ListTag();
            journalDialogs.forEach((id,entries)->{
                CompoundTag log=new CompoundTag();log.putUUID("Player",id);
                ListTag ids=new ListTag();for(String entry:entries)ids.add(StringTag.valueOf(entry));
                log.put("Dialogs",ids);history.add(log);
            });
            n.put("JournalHistory",history);
            return n;
        }
        static Team read(CompoundTag n){
            Team t=new Team(n.getUUID("Id"),n.getUUID("Leader"));t.members.clear();
            for(Tag raw:n.getList("Members",Tag.TAG_COMPOUND))t.members.add(((CompoundTag)raw).getUUID("Id"));
            t.rosterRevision=n.getInt("RosterRevision");t.stateRevision=n.getInt("StateRevision");
            t.activeQuest=n.contains("ActiveQuest")?n.getString("ActiveQuest"):"Q01a";
            t.substepMask=n.getInt("SubstepMask");t.chapterCompleteMask=n.getInt("ChapterCompleteMask");t.letterMask=n.getInt("LetterMask");
            t.portraitSeenMask=n.getInt("PortraitSeenMask");t.evidenceMask=n.getInt("EvidenceMask");t.sideMask=n.getInt("SideMask");
            t.captainSeal=n.getBoolean("CaptainSeal");t.legacyCaptainPresented=n.getBoolean("LegacyCaptainPresented");
            t.sealedCargoProof=n.getBoolean("SealedCargoProof");t.legacySalvage=n.getBoolean("LegacySalvage");t.rights=Math.max(1,n.getInt("Rights"));
            t.shipId=n.hasUUID("ShipId")?n.getUUID("ShipId"):null;
            t.anchorX=n.getDouble("AnchorX");t.anchorY=n.getDouble("AnchorY");t.anchorZ=n.getDouble("AnchorZ");
            t.homeX=n.contains("HomeX")?n.getDouble("HomeX"):t.anchorX;
            t.homeY=n.contains("HomeY")?n.getDouble("HomeY"):t.anchorY;
            t.homeZ=n.contains("HomeZ")?n.getDouble("HomeZ"):t.anchorZ;
            t.returnX=n.getDouble("ReturnX");t.returnY=n.getDouble("ReturnY");t.returnZ=n.getDouble("ReturnZ");
            t.sceneRevision=n.getInt("SceneRevision");t.battleAttempt=n.getInt("BattleAttempt");t.battleRevision=n.getInt("BattleRevision");
            t.battlePhase=n.getInt("BattlePhase");t.battleCounter=n.getInt("BattleCounter");t.battleTicks=n.getInt("BattleTicks");
            t.cooldownUntil=n.getLong("CooldownUntil");t.offlineSince=n.getLong("OfflineSince");
            t.separationCommitted=n.getBoolean("SeparationCommitted");t.victoryCommitted=n.getBoolean("VictoryCommitted");
            t.rescueCommitted=n.getBoolean("RescueCommitted");t.epilogueSeen=n.getBoolean("EpilogueSeen");
            t.lampOn=n.getBoolean("LampOn");t.bellCalibrated=n.getBoolean("BellCalibrated");t.galleryResolved=n.getBoolean("GalleryResolved");
            t.signalMask=n.getInt("SignalMask");t.trialMask=n.getInt("TrialMask");
            t.watchShips=readArray(n,"WatchShips",4);t.watchEvidence=readArray(n,"WatchEvidence",3);t.gallery=readArray(n,"Gallery",16);
            t.galleryPlayedMask=n.getInt("GalleryPlayedMask");
            CompoundTag times=n.getCompound("QuestTimes");for(String key:times.getAllKeys())t.questTimes.put(key,times.getLong(key));
            for(Tag raw:n.getList("Flags",Tag.TAG_STRING))t.flags.add(raw.getAsString());
            for(Tag raw:n.getList("JournalHistory",Tag.TAG_COMPOUND)){
                CompoundTag log=(CompoundTag)raw;
                if(!log.hasUUID("Player"))continue;
                Set<String> entries=new LinkedHashSet<>();
                for(Tag entry:log.getList("Dialogs",Tag.TAG_STRING)){
                    if(CampaignJournal.DIALOGS.contains(entry.getAsString()))entries.add(entry.getAsString());
                }
                if(!entries.isEmpty())t.journalDialogs.put(log.getUUID("Player"),entries);
            }
            if(!t.questTimes.containsKey(t.activeQuest))t.questTimes.put(t.activeQuest,0L);
            return t;
        }
        private static int[] readArray(CompoundTag n,String key,int size){
            int[] source=n.getIntArray(key),result=new int[size];Arrays.fill(result,-1);
            for(int i=0;i<Math.min(size,source.length);i++)result[i]=source[i];return result;
        }
    }
}

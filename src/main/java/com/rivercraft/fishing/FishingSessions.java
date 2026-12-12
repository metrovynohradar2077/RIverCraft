package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RiverCraft.ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FishingSessions {
    private enum Stage { CAST, WAIT, BITE, FIGHT }
    private static int skillSequence;
    private static final Map<UUID, Session> ACTIVE = new HashMap<>();
    private static final Map<ServerLevel, List<Spot>> SPOTS = new WeakHashMap<>();
    private record Spot(BlockPos pos, String profile, long expires) {}
    private record Species(Item item, double min, double max, double strength, String food, String habitat) {}
    private static final class Session {
        final FishingHook hook; final ItemStack rod; final TackleRod type;
        final GearItem reel, line, hookPart, bait;
        final long castAt;
        final boolean lava, abyss; final int lure, luck;
        Stage stage = Stage.CAST;
        long biteEnds, reelUntil, lastDrag, fightAt, lastInput, nextGalleryScan;
        int waitWork, galleryMask;
        BlockPos galleryOrigin;
        boolean dragHeld;
        int drag = 50, stressTicks = 0, wear = 0;
        double stamina = 100, distance, tension, weight;
        Species fish;
        double target = .5, cursor = .5, velocity = 0, fishVelocity = 0, goal = .5, progress = .20;
        long nextMove = 0, surgeUntil = 0;
        long skillAt, nextSkill, feedbackUntil;
        int skillId, skillCount, skillResult;
        SkillCheck.Window skill;
        UUID shipId;
        Session(FishingHook hook, ItemStack rod, TackleRod type, GearItem reel, GearItem line, GearItem hookPart, GearItem bait, long now) {
            this.hook = hook; this.rod = rod; this.type = type; this.reel = reel; this.line = line; this.hookPart = hookPart; this.bait = bait; castAt = now;
            lava = hook instanceof LavaFishingHook;
            abyss = hook instanceof VoidFishingHook;
            lure = FishingBalance.level(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FISHING_SPEED, rod));
            luck = FishingBalance.level(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FISHING_LUCK, rod));
        }
    }
    private static void notice(ServerPlayer p, String key, Object... args) {
        FishingNetwork.send(p, FishingNetwork.State.notice(FishingNetwork.NOTICE,
            Component.translatable("rivercraft." + key, args), ItemStack.EMPTY));
    }
    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent sound) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, 0.7F, 1.0F);
    }
    public static void cast(ServerPlayer p, ItemStack rod, TackleRod type) {
        GearItem reel = Gear.item(rod, Gear.Kind.REEL), line = Gear.item(rod, Gear.Kind.LINE), hookPart = Gear.item(rod, Gear.Kind.HOOK), bait = Gear.item(rod, Gear.Kind.BAIT);
        if (reel == null || line == null || hookPart == null || bait == null) { notice(p, "missing"); return; }
        boolean lava = type.style.equals("infernal"), abyss = type.style.equals("void");
        boolean oceanCast = p.serverLevel().dimension()==ForgottenOcean.LEVEL;
        if (abyss && !oceanCast && !p.serverLevel().dimension().equals(net.minecraft.world.level.Level.END)) { notice(p,"void.dimension"); return; }
        if (abyss && (!line.profile.equals("line_void") || !hookPart.profile.equals("hook_void") || !bait.profile.equals("void"))) { notice(p,"void.requirements"); return; }
        if (lava && (!line.profile.equals("line_basalt") || !hookPart.profile.equals("hook_obsidian") || !bait.profile.equals("ember"))) { notice(p,"lava.requirements"); return; }
        if (!lava && !abyss && (bait.profile.equals("ember") || bait.profile.equals("void") || type.style.equals("spinning") != bait.profile.equals("lure"))) { notice(p, "wrong_bait"); return; }
        Session previous = ACTIVE.remove(p.getUUID());
        if (previous != null && !previous.hook.isRemoved()) previous.hook.discard();
        ServerLevel level = p.serverLevel();
        // Vanilla hook supplies rendering and water physics. Delay its own bite timer;
        // custom server state owns the bite window, catch and fight, never vanilla retrieve().
        FishingHook hook = abyss && !oceanCast ? new VoidFishingHook(p, level) : lava && !oceanCast ? new LavaFishingHook(p, level) : new FishingHook(p, level, 0, 0);
        try {
            // SRG field for timeUntilLured, checked against the supplied 1.20.1 mappings.
            ObfuscationReflectionHelper.setPrivateValue(FishingHook.class, hook, 72000, "f_37090_");
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("RiverCraft: could not delay vanilla bobber bite", ex);
        }
        hook.setDeltaMovement(hook.getDeltaMovement().scale(type.cast));
        if (!level.addFreshEntity(hook)) { hook.discard(); return; }
        Session session = new Session(hook, rod, type, reel, line, hookPart, bait, level.getGameTime());
        var vessel=FishingShip.fishingPlatform(p); if(vessel!=null)session.shipId=vessel.getUUID();
        ACTIVE.put(p.getUUID(), session);
        Gear.consume(rod, Gear.Kind.BAIT, p.getAbilities().instabuild);
        p.getInventory().setChanged();
        p.awardStat(Stats.ITEM_USED.get(type));
        p.getCooldowns().addCooldown(type, 12);
        sound(p, SoundEvents.FISHING_BOBBER_THROW);
        hud(p, session, level.getGameTime());
    }
    static boolean blocksPacking(ServerPlayer player,FishingShip ship){
        return player.fishing!=null || ACTIVE.containsKey(player.getUUID())
            || ACTIVE.values().stream().anyMatch(session->ship.getUUID().equals(session.shipId) && !session.hook.isRemoved());
    }

    public static boolean owns(FishingHook hook) {
        var owner = hook.getPlayerOwner();
        Session session = owner == null ? null : ACTIVE.get(owner.getUUID());
        return session != null && session.hook == hook;
    }
    public static void interact(ServerPlayer p, ItemStack rod) {
        Session s = ACTIVE.get(p.getUUID());
        if (s == null || s.rod != rod || p.fishing != s.hook) {
            if (p.fishing != null) p.fishing.discard();
            if (s != null) finish(p, s, "cancel", false, false);
            return;
        }
        long now = p.serverLevel().getGameTime();
        if (s.stage == Stage.BITE && now <= s.biteEnds) {
            s.stage = Stage.FIGHT; s.fightAt = now; s.reelUntil = now;
            s.lastInput = now; s.lastDrag = now - 10; s.dragHeld = false;
            s.distance = Mth.clamp(Math.sqrt(p.distanceToSqr(s.hook)), 5.0, 24.0);
            s.nextMove = now; s.nextSkill=now+65+p.getRandom().nextInt(36); hud(p,s,now);
            sound(p, SoundEvents.FISHING_BOBBER_RETRIEVE);
        } else if (s.stage != Stage.FIGHT) finish(p, s, "cancel", false, false);
        // During the fight, the dedicated input packet owns the held state.
        // Repeated vanilla use packets must not prolong a released button.
    }
    public static void input(ServerPlayer p, boolean reel, boolean adjustDrag) {
        Session s = ACTIVE.get(p.getUUID());
        if (s == null || s.stage != Stage.FIGHT || !p.isAlive() || p.fishing != s.hook ||
            p.getMainHandItem() != s.rod || s.hook.isRemoved() || s.hook.level() != p.serverLevel()) return;
        long now = p.serverLevel().getGameTime();
        if (now - s.lastInput > 12) s.dragHeld = false;
        s.lastInput = now;
        if (adjustDrag && !s.dragHeld && now - s.lastDrag >= 10) {
            s.drag = s.drag == 100 ? 25 : s.drag + 25;
            s.lastDrag = now;
        }
        s.dragHeld = adjustDrag;
        // Heartbeats expire on a disconnect, stall or lost focus.
        s.reelUntil = reel && !adjustDrag ? now + 10 : now - 1;
    }
    public static void skillPress(ServerPlayer p,int id) {
        Session s=ACTIVE.get(p.getUUID());
        if(s==null || s.stage!=Stage.FIGHT || s.skill==null || s.skillId!=id || !p.isAlive()
            || p.getMainHandItem()!=s.rod || p.fishing!=s.hook || s.hook.isRemoved() || s.hook.level()!=p.serverLevel()) return;
        long now=p.serverLevel().getGameTime();
        resolveSkill(p,s,now,s.skill.hit(now-s.skillAt));
        hud(p,s,now);
    }
    private static void resolveSkill(ServerPlayer p,Session s,long now,boolean hit) {
        if(s.skill==null) return;
        s.skill=null; s.skillResult=hit?SkillCheck.HIT:SkillCheck.MISS; s.feedbackUntil=now+20;
        s.nextSkill=now+100+p.getRandom().nextInt(61);
        s.progress=SkillCheck.progress(s.progress,hit);
        s.stamina=SkillCheck.stamina(s.stamina,hit);
        s.distance=SkillCheck.distance(s.distance,hit);
        s.nextMove=now; s.surgeUntil=now;
        sound(p,hit?SoundEvents.EXPERIENCE_ORB_PICKUP:SoundEvents.ITEM_BREAK);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        Session s = ACTIVE.get(p.getUUID());
        if (s == null) return;
        ServerLevel level = p.serverLevel(); long now = level.getGameTime();
        if (!p.isAlive() || p.getMainHandItem() != s.rod || p.fishing != s.hook || s.hook.isRemoved() || s.hook.level() != level || p.distanceToSqr(s.hook) > 1024) {
            finish(p, s, "cancel", false, false); return;
        }
        if (s.hook.getHookedIn() != null) { finish(p, s, "cancel", false, false); return; }
        BlockPos pos = s.hook.blockPosition();
        boolean water = s.hook.isInWater() || level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos.below()).is(FluidTags.WATER);
        boolean lava = s.hook instanceof LavaFishingHook infernal && infernal.anchored();
        boolean valid = s.abyss ? s.hook instanceof VoidFishingHook v && v.anchored() : s.lava ? lava : water && LavaFishingHook.lavaAt(s.hook) == null;
        if (level.dimension()==ForgottenOcean.LEVEL && water && (s.type.style.equals("infernal") || s.type.style.equals("void"))) valid = level.getFluidState(pos).getFluidType()==ForgottenOcean.TYPE.get() || level.getFluidState(pos.below()).getFluidType()==ForgottenOcean.TYPE.get();
        if (s.abyss && (water || LavaFishingHook.lavaAt(s.hook)!=null)) { finish(p,s,"void.only",false,false); return; }
        if (s.stage == Stage.CAST) {
            if (s.lava && water && !lava) { finish(p,s,"lava.only",false,false); return; }
            if (!s.lava && !s.abyss && LavaFishingHook.lavaAt(s.hook) != null) { finish(p,s,"lava.rod_required",false,false); return; }
            if (valid) {
                s.stage = Stage.WAIT;
                String feed = s.lava || s.abyss ? "" : feedAt(p, s, pos, now);
                s.fish = choose(p, s, pos, feed);
                var vessel=ShipCollision.supporting(p);
                if(vessel!=null && vessel.has(Ships.Rig.SONAR))
                    p.displayClientMessage(Ships.msg("echo."+new ItemStack(s.fish.item()).getRarity().name().toLowerCase(java.util.Locale.ROOT)),true);
                double r = p.getRandom().nextDouble();
                double sizeBias = s.hookPart.power == 1 ? 3.6 : s.hookPart.power == 3 ? 2.1 : 2.8;
                if (s.bait == RiverCraft.BAIT_BOILIE.get()) sizeBias *= 0.85;
                s.weight = Math.round((s.fish.min() + (s.fish.max() - s.fish.min()) * Math.pow(r, sizeBias)) * 100.0) / 100.0;
                int wait = 110 + p.getRandom().nextInt(230);
                if (!feed.isEmpty()) wait = (int)(wait * 0.68);
                if (!s.lava && !s.abyss && level.isRainingAt(pos.above())) wait = (int)(wait * 0.8);
                if (s.type.style.equals("feeder")) wait = (int)(wait * 0.85);
                // Abstract visibility: fluorocarbon is less noticeable than braid.
                if (s.line.profile.equals("line_fluoro")) wait = (int)(wait * 0.90);
                if (s.line.profile.equals("line_braid")) wait = (int)(wait * 1.08);
                s.waitWork = Math.max(45, s.abyss ? (int)(wait * 1.25) : s.lava ? (int)(wait * 1.15) : wait) * 200;
                updateGallery(p,s,now);
                hud(p,s,now);
            } else if (now - s.castAt > 120) finish(p, s, s.abyss ? "void.only" : s.lava ? "lava.only" : "no_water", false, false);
            else if (now % 4 == 0) hud(p,s,now);
            return;
        }
        if (!valid) { finish(p, s, s.abyss ? "void.only" : s.lava ? "lava.only" : "no_water", false, false); return; }
        if (s.stage == Stage.WAIT) {
            // Refresh once per second, and immediately when entering a different block.
            // Moving away or removing a portrait affects the remaining wait, not past ticks.
            if (now >= s.nextGalleryScan || !p.blockPosition().equals(s.galleryOrigin)) updateGallery(p,s,now);
            var vessel=ShipCollision.supporting(p); if(vessel!=null) s.waitWork -= 2*vessel.fishingBonus();
            s.waitWork -= FishingBalance.waitWork(s.galleryMask,s.lure)+2*RelicBalance.speed(FisherArmor.equipped(p),FisherArmor.full(p));
            if (s.waitWork <= 0) {
                s.stage = Stage.BITE; s.biteEnds = now + 55;
                if (!s.lava && !s.abyss) s.hook.setDeltaMovement(s.hook.getDeltaMovement().add(0, -0.13, 0));
                level.sendParticles(s.abyss ? ParticleTypes.PORTAL : s.lava ? ParticleTypes.LAVA : ParticleTypes.SPLASH, s.hook.getX(), s.hook.getY(), s.hook.getZ(), 12, 0.3, 0.1, 0.3, 0.08);
                sound(p, SoundEvents.FISHING_BOBBER_SPLASH); hud(p,s,now);
            } else if (now % 4 == 0) hud(p,s,now);
            return;
        }
        if (s.stage == Stage.BITE) {
            if (now > s.biteEnds) finish(p, s, "missed", false, false);
            else hud(p,s,now);
            return;
        }
        fight(p, s, now);
    }
    private static String feedAt(ServerPlayer p, Session s, BlockPos pos, long now) {
        List<Spot> spots = SPOTS.computeIfAbsent(p.serverLevel(), l -> new ArrayList<>());
        spots.removeIf(spot -> spot.expires() <= now);
        Spot nearest = null; double best = 65;
        for (Spot spot : spots) {
            double d = spot.pos().distSqr(pos);
            if (d < best) { nearest = spot; best = d; }
        }
        GearItem feed = Gear.item(s.rod, Gear.Kind.FEED);
        if (feed != null && (nearest == null || !nearest.profile().equals(feed.profile))) {
            if (Gear.consume(s.rod, Gear.Kind.FEED, p.getAbilities().instabuild)) {
                if (nearest != null) spots.remove(nearest);
                if (spots.size() >= 256) spots.remove(0);
                spots.add(new Spot(pos.immutable(), feed.profile, now + 6000));
                p.getInventory().setChanged();
                p.serverLevel().sendParticles(ParticleTypes.SPLASH, s.hook.getX(), s.hook.getY(), s.hook.getZ(), 18, 0.4, 0.1, 0.4, 0.05);
                return feed.profile;
            }
        }
        return nearest == null ? "" : nearest.profile();
    }
    private static final class Catalog {
        static final Species[] FISH = {
            new Species(ForgottenOcean.SPECTRAL_HERRING.get(), 0.22, 5, 1.00, "worm", "forgotten_lighthouse"),
            new Species(ForgottenOcean.LUNAR_CARP.get(), 0.50, 19, 1.14, "carp", "forgotten_lighthouse"),
            new Species(ForgottenOcean.CORAL_PERCH.get(), 0.36, 12, 1.28, "predator", "sunken_kingdom"),
            new Species(ForgottenOcean.SILVER_MORAY.get(), 0.60, 24, 1.42, "predator", "crystal_archipelago"),
            new Species(ForgottenOcean.RUNIC_STURGEON.get(), 0.82, 35, 1.56, "worm", "sunken_kingdom"),
            new Species(ForgottenOcean.DEAD_LANTERN.get(), 0.68, 28, 1.70, "predator", "great_abyss"),
            new Species(ForgottenOcean.CRYSTAL_RAY.get(), 0.76, 32, 1.84, "worm", "crystal_archipelago"),
            new Species(ForgottenOcean.ROYAL_EEL.get(), 1.02, 45, 1.98, "predator", "sunken_kingdom"),
            new Species(ForgottenOcean.WHALEFISH.get(), 1.42, 65, 2.12, "bream", "great_abyss"),
            new Species(ForgottenOcean.ANCIENT_LEVIATHAN.get(), 2.12, 100, 2.26, "predator", "great_abyss"),
            new Species(RiverCraft.PERCH.get(), .08, 2.0, 1.1, "predator", "fresh"),
            new Species(RiverCraft.PIKE.get(), .35, 12, 1.25, "predator", "fresh"),
            new Species(RiverCraft.TROUT.get(), .2, 6, 1.2, "predator", "river"),
            new Species(RiverCraft.TUNA.get(), .8, 22, 1.4, "predator", "ocean"),
            new Species(RiverCraft.EEL.get(), .2, 4, 1.1, "worm", "night"),
            new Species(RiverCraft.CAVE_FISH.get(), .1, 3, .9, "worm", "cave"),
            new Species(RiverCraft.CARP.get(), .4, 18, 1.15, "carp", "fresh"),
            new Species(RiverCraft.CRUSIAN.get(), .08, 2.5, .85, "carp", "fresh"),
            new Species(RiverCraft.BREAM.get(), .15, 5, .9, "bream", "fresh"),
            new Species(RiverCraft.CATFISH.get(), .8, 25, 1.35, "worm", "night"),
            new Species(RiverCraft.ROACH.get(), .04, 1.4, .8, "bream", "fresh"),
            new Species(RiverCraft.TENCH.get(), .15, 5, 1.0, "carp", "fresh"),
            new Species(RiverCraft.ZANDER.get(), .3, 10, 1.2, "predator", "river"),
            new Species(RiverCraft.GRASS_CARP.get(), .5, 20, 1.2, "carp", "fresh"),
            new Species(RiverCraft.MOONFIN.get(), .25, 7, 1.45, "predator", "moon"),
            new Species(RiverCraft.CRYPT_EEL.get(), .4, 12, 1.65, "worm", "crypt"),
            new Species(RiverCraft.ABYSS_LANTERN.get(), 1.2, 18, 1.85, "predator", "abyss"),
            new Species(RiverCraft.GRAYLING.get(), 0.12, 4, 1.05, "predator", "river"),
            new Species(RiverCraft.STURGEON.get(), 0.8, 28, 1.45, "worm", "river"),
            new Species(RiverCraft.SILVER_BURBOT.get(), 0.2, 8, 1.25, "worm", "night"),
            new Species(RiverCraft.MACKEREL.get(), 0.15, 4, 1.15, "predator", "ocean"),
            new Species(RiverCraft.SWORDFISH.get(), 1.2, 26, 1.6, "predator", "ocean"),
            new Species(RiverCraft.GHOST_KOI.get(), 0.3, 8, 1.4, "carp", "moon"),
            new Species(RiverCraft.CRYSTAL_GOBY.get(), 0.06, 2, 1.05, "worm", "cave"),
            new Species(RiverCraft.EMBER_ROACH.get(), 0.1, 3, 1.0, "ember", "lava"),
            new Species(RiverCraft.MAGMA_CARP.get(), 0.5, 13, 1.3, "ember", "lava"),
            new Species(RiverCraft.BASALT_STURGEON.get(), 0.7, 22, 1.5, "ember", "lava"),
            new Species(RiverCraft.SOUL_EEL.get(), 0.25, 10, 1.5, "ember", "lava_soul"),
            new Species(RiverCraft.CRIMSON_PIKE.get(), 0.4, 16, 1.45, "ember", "lava_crimson"),
            new Species(RiverCraft.OBSIDIAN_ANGLER.get(), 0.9, 24, 1.8, "ember", "lava_rare"),
            new Species(RiverCraft.INFERNAL_LEVIATHAN.get(), 1.8, 32, 1.95, "ember", "lava_legend"),
            new Species(RiverCraft.ASH_RAY.get(), 0.4, 11, 1.25, "ember", "lava"),
            new Species(RiverCraft.VOID_MINNOW.get(), 0.08, 3, 1.05, "void", "void"),
            new Species(RiverCraft.CHORUS_CARP.get(), 0.4, 12, 1.3, "void", "void"),
            new Species(RiverCraft.STAR_RAY.get(), 0.5, 15, 1.45, "void", "void"),
            new Species(RiverCraft.RIFT_EEL.get(), 0.3, 18, 1.55, "void", "void_rare"),
            new Species(RiverCraft.ECLIPSE_ANGLER.get(), 1, 25, 1.8, "void", "void_rare"),
            new Species(RiverCraft.ASTRAL_LEVIATHAN.get(), 2, 38, 1.95, "void", "void_legend")
        };
    }

    static java.util.List<Item> oceanSpecies(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,
                                            boolean localOnly) {
        return java.util.Arrays.stream(Catalog.FISH)
            .filter(f->ForgottenOcean.isOceanHabitat(f.habitat()) ? localSpecies(biome,f) : !localOnly)
            .map(Species::item).toList();
    }

    private static boolean localSpecies(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,Species fish) {
        return biome.is(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
            ForgottenOcean.id(fish.habitat())));
    }

    private static Species choose(ServerPlayer p, Session s, BlockPos pos, String feed) {
        Species[] fish = Catalog.FISH;
        ServerLevel level = p.serverLevel(); var biome = level.getBiome(pos);
        boolean ocean = biome.is(BiomeTags.IS_OCEAN), river = biome.is(BiomeTags.IS_RIVER), cave = pos.getY() < 30 && !level.canSeeSky(pos.above());
        boolean deepOcean = biome.is(BiomeTags.IS_DEEP_OCEAN);
        boolean soul = biome.is(net.minecraft.world.level.biome.Biomes.SOUL_SAND_VALLEY);
        boolean crimson = biome.is(net.minecraft.world.level.biome.Biomes.CRIMSON_FOREST);
        boolean astral = level.dimension()==ForgottenOcean.LEVEL && (level.getFluidState(pos).getFluidType()==ForgottenOcean.TYPE.get() || level.getFluidState(pos.below()).getFluidType()==ForgottenOcean.TYPE.get());
        var vessel=ShipCollision.supporting(p);
        double[] weights = new double[fish.length]; double total = 0;
        for (int i = 0; i < fish.length; i++) {
            Species f = fish[i];

            boolean nativeFish = ForgottenOcean.isOceanHabitat(f.habitat());
            if (nativeFish && !(astral && localSpecies(biome,f))) continue;
            if (!astral && !AbyssBalance.habitat(s.lava,s.abyss,f.habitat())) continue;
            double w = switch (f.habitat()) {
                case "void" -> 6;
                case "void_rare" -> .8;
                case "void_legend" -> .25;
                case "lava" -> 6;
                case "lava_soul" -> soul ? 3 : .25;
                case "lava_crimson" -> crimson ? 6 : 1;
                case "lava_rare" -> 0.7;
                case "lava_legend" -> 0.22;
                case "ocean" -> ocean ? 8 : 0;
                case "moon" -> !ocean && !cave && level.isNight() ? .65 : 0;
                case "crypt" -> cave ? 1.1 : 0;
                case "abyss" -> deepOcean && level.isNight() ? .65 : 0;
                case "cave" -> cave ? 10 : 0;
                case "river" -> !ocean && !cave ? (river ? 6 : 1.5) : 0;
                case "night" -> !ocean && !cave ? (level.isNight() ? 6 : 0.7) : 0;
                default -> !ocean && !cave ? 4 : 0;
            };
            if (astral) w = nativeFish ? 22.0 / f.max() : Math.max(.4, w);
            if (s.bait.profile.equals("lure")) w *= f.food().equals("predator") ? 5 : 0.08;
            else if (s.bait.profile.equals(f.food())) w *= 4;
            else if (s.bait.profile.equals("worm")) w *= 1.5;
            else w *= 0.35;
            if (feed.equals(f.food())) w *= 3;
            else if (feed.equals("universal")) w *= 1.2;
            if (s.type.style.equals("carp") && f.food().equals("carp")) w *= 2;
            if (s.hookPart.power == 1 && f.max() > 8) w *= 0.25;
            if (s.hookPart.power == 3 && f.max() < 3) w *= 0.25;
            if (new ItemStack(f.item()).getRarity() == net.minecraft.world.item.Rarity.RARE ||
                new ItemStack(f.item()).getRarity() == net.minecraft.world.item.Rarity.EPIC) w = RelicBalance.rare(FishingBalance.rareWeight(w,s.luck),FisherArmor.equipped(p));
            if(vessel!=null && new ItemStack(f.item()).getRarity().ordinal()>=net.minecraft.world.item.Rarity.RARE.ordinal()){
                w*=vessel.rareWeightFactor();

            }
            weights[i] = w; total += w;
        }
        double roll = p.getRandom().nextDouble() * total;
        for (int i = 0; i < fish.length; i++) { if (weights[i] > 0 && (roll -= weights[i]) <= 0) return fish[i]; }
        for (int i=fish.length-1;i>=0;i--) if (weights[i]>0) return fish[i];
        return s.abyss ? fish[fish.length-1] : s.lava ? fish[fish.length-7] : fish[10];
    }
    private static void updateGallery(ServerPlayer p, Session s, long now) {
        s.galleryMask = GalleryScanner.nearby(p);
        s.galleryOrigin = p.blockPosition().immutable();
        s.nextGalleryScan = now + 20;
    }
    private static double zone(Session s) {
        return Mth.clamp(.14 + s.reel.speed * .035 + s.hookPart.power * .012 - s.weight * .002, .13, .24);
    }
    private static void hud(ServerPlayer p, Session s, long now) {
        int stage = switch (s.stage) {
            case CAST -> FishingNetwork.CAST; case WAIT -> FishingNetwork.WAIT;
            case BITE -> FishingNetwork.BITE; case FIGHT -> FishingNetwork.FIGHT;
        };
        boolean fighting = stage == FishingNetwork.FIGHT;
        var vessel=ShipCollision.supporting(p);
        int shipSpeed=vessel!=null?vessel.fishingBonus():0;
        FishingNetwork.send(p, new FishingNetwork.State(stage,
            fighting ? s.fish.item().getDescription() : stage == FishingNetwork.WAIT && (s.galleryMask != 0 || s.lure != 0 || s.lava || s.abyss || shipSpeed>0 || RelicBalance.speed(FisherArmor.equipped(p),FisherArmor.full(p))>0)
                ? Component.translatable(s.abyss ? "rivercraft.void.hud" : s.lava ? "rivercraft.lava.hud" : "rivercraft.enchant.hud", GalleryBonus.count(s.galleryMask), GalleryBonus.displayPercent(s.galleryMask), shipSpeed+12*s.lure+RelicBalance.speed(FisherArmor.equipped(p),FisherArmor.full(p)))
                : Component.empty(),
            fighting ? new ItemStack(s.fish.item()) : ItemStack.EMPTY,
            (float)s.target,(float)s.cursor,(float)zone(s),(float)s.progress,(float)s.tension,
            (float)(s.stamina/100),(float)s.distance,s.drag,(float)Mth.clamp((s.biteEnds-now)/55.0,0,1),now<s.surgeUntil,
            (float)s.fishVelocity,(float)s.velocity,Math.abs(s.target-s.cursor)<=zone(s),
            s.skill==null?0:s.skillId,s.skill==null?0:(int)(now-s.skillAt),s.skill==null?0:s.skill.duration(),
            s.skill==null?0:s.skill.start(),s.skill==null?0:s.skill.width(),now<s.feedbackUntil?s.skillResult:0));
    }
    private static void fight(ServerPlayer p, Session s, long now) {
        boolean reel = now <= s.reelUntil;
        double capacity = Math.min(s.type.power, s.line.power);
        double difficulty = Mth.clamp(s.fish.strength() + s.weight / 18.0, .8, 2.5);
        // The reaction check temporarily freezes the ordinary control bar and load.
        if(s.skill!=null) {
            if(s.skill.expired(now-s.skillAt)) resolveSkill(p,s,now,false);
            hud(p,s,now); return;
        }
        if(now-s.fightAt>3600 || s.distance>31.5) { finish(p,s,"escaped",true,false); return; }
        if(s.skillCount<SkillCheck.MAX_PER_FIGHT && now>=s.nextSkill && s.stamina>22 && s.distance>1 && s.tension<=1
            && SkillCheck.eligible(s.fish.strength(),s.weight)) {
            s.skill=SkillCheck.window(difficulty,p.getRandom().nextInt(10000));
            s.skillAt=now; s.skillCount++; s.skillResult=0;
            if(++skillSequence<=0) skillSequence=1;
            s.skillId=skillSequence; s.velocity=0; s.fishVelocity=0;
            sound(p,SoundEvents.AMETHYST_BLOCK_CHIME); hud(p,s,now); return;
        }
        if (now >= s.nextMove) {
            s.goal = .08 + p.getRandom().nextDouble() * .84;
            s.nextMove = now + 22 + p.getRandom().nextInt(35);
            if (s.stamina > 30 && p.getRandom().nextDouble() < .23 * difficulty) s.surgeUntil = now + 13 + p.getRandom().nextInt(12);
        }
        boolean surge = now < s.surgeUntil;
        double speed = (.012 + difficulty * .009) * (surge ? 1.65 : 1) * (.55 + s.stamina / 220);
        var fishMove = FishingMotion.fish(s.target, s.fishVelocity, s.goal, speed);
        s.target = fishMove.position(); s.fishVelocity = fishMove.velocity();
        var cursorMove = FishingMotion.cursor(s.cursor, s.velocity, reel);
        s.cursor = cursorMove.position(); s.velocity = cursorMove.velocity();
        boolean aligned = Math.abs(s.target-s.cursor) <= zone(s);
        double drag = Math.min(s.reel.power*s.drag/100.0,capacity*1.25);
        double force = s.weight*s.fish.strength()*(.25+.75*s.stamina/100)*(surge?1.55:1);
        double load = Math.min(force+(reel?drag*.55:0),drag+(reel?.35:.08));
        s.tension = FishingMotion.ease(s.tension, load/Math.max(.1,capacity), .30);
        if (s.tension > 1) { s.stressTicks++; if(now%5==0) s.wear++; }
        else s.stressTicks=Math.max(0,s.stressTicks-2);
        if (s.stressTicks>=24) { finish(p,s,"snap",true,true); return; }
        double pull = Mth.clamp(drag/Math.max(.4,force),.15,2.5);
        if (aligned && s.tension <= 1) {
            s.progress = Math.min(1,s.progress+(.0055+.002*pull)*s.reel.speed);
            s.stamina = Math.max(0,s.stamina-(.30+.13*pull));
            s.distance = Math.max(.6,s.distance-(.045+.032*pull)*s.reel.speed);
        } else {
            s.progress = Math.max(0,s.progress-(surge?.0055:.0032));
            s.stamina = Math.min(100,s.stamina+.045);
            s.distance += surge?.045:.018;
        }
        if (s.progress<=0 || s.distance>31.5 || now-s.fightAt>3600) { finish(p,s,"escaped",true,false); return; }
        if (s.progress>=1 && s.distance<=1 && s.stamina<=22) { land(p,s); return; }
        hud(p,s,now); // One authoritative snapshot per tick during the fight.
        if (now%20==0) p.serverLevel().sendParticles(s.abyss ? ParticleTypes.PORTAL : s.lava ? ParticleTypes.LAVA : ParticleTypes.SPLASH,s.hook.getX(),s.hook.getY(),s.hook.getZ(),surge?9:3,.15,.1,.15,.02);
    }
    private static void land(ServerPlayer p, Session s) {
        if (AbyssBalance.treasure(s.lava,s.abyss, s.hook.isInWater() || p.serverLevel().getFluidState(s.hook.blockPosition()).is(FluidTags.WATER) || p.serverLevel().getFluidState(s.hook.blockPosition().below()).is(FluidTags.WATER))) TreasureItem.bonus(p);
        if (FishingBosses.trySpawn(p,s.lava,s.abyss)) {
            finish(p,s,null,true,false);
            p.awardStat(Stats.FISH_CAUGHT);
            notice(p,"boss.hooked");
            return;
        }
        ItemStack fish = new ItemStack(s.fish.item());
        fish.getOrCreateTag().putDouble("rc_weight", s.weight);
        boolean trophy = s.weight >= s.fish.max() * .7;
        fish.getOrCreateTag().putBoolean("rc_trophy", trophy);
        CampaignEvents.fishLanded(p,s.hook,fish);
        OceanSalvage.landed(p,s.hook);
        recordLandedFish(p,s.shipId,fish);
        if(OceanMaterials.ocean(p.level())){
            if(p.getRandom().nextInt(trophy?5:12)==0)p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.PEARL.get()));
            if(trophy && fish.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,ForgottenOcean.id("scale_fish"))))
                p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.SCALE.get()));
            if(p.getRandom().nextInt(trophy?7:16)==0)
                p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.DROWNED_GOLD.get()));
            if((s.fish.item()==ForgottenOcean.DEAD_LANTERN.get() || s.fish.item()==ForgottenOcean.ROYAL_EEL.get()
                || s.fish.item()==ForgottenOcean.WHALEFISH.get()) && p.getRandom().nextInt(trophy?2:4)==0)
                p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.SIREN_SILK.get()));
            if((s.fish.item()==ForgottenOcean.CRYSTAL_RAY.get() || s.fish.item()==ForgottenOcean.RUNIC_STURGEON.get()
                || s.fish.item()==ForgottenOcean.SILVER_MORAY.get()) && p.getRandom().nextInt(trophy?2:5)==0)
                p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.STORM_SALT.get(),trophy?2:1));
            if(s.fish.item()==ForgottenOcean.ANCIENT_LEVIATHAN.get())
                p.getInventory().placeItemBackInInventory(new ItemStack(OceanMaterials.LEVIATHAN_BONE.get(),trophy?2:1));
        }
        if (!fish.isEmpty()) {
            p.getInventory().add(fish);
            if (!fish.isEmpty()) p.drop(fish, false);
        }
        // Vanilla XP orbs apply Mending before granting the remaining XP.
        ExperienceOrb.award(p.serverLevel(), p.position(), trophy ? 6 : 2);
        p.awardStat(Stats.FISH_CAUGHT);
        sound(p, SoundEvents.FISHING_BOBBER_RETRIEVE);
        finish(p, s, null, true, false);
        FishingNetwork.send(p, FishingNetwork.State.notice(FishingNetwork.CAUGHT,
            Component.translatable(trophy ? "rivercraft.trophy_catch" : "rivercraft.catch",
                s.fish.item().getDescription(), String.format(java.util.Locale.ROOT, "%.2f", s.weight)),
            new ItemStack(s.fish.item())));
    }
    static void recordLandedFish(ServerPlayer player,UUID castShip,ItemStack fish) {
        var ship=FishingShip.fishingPlatform(player);
        if(ship!=null && ship.getUUID().equals(castShip))ship.recordCatch(player,fish);
    }
    private static void finish(ServerPlayer p, Session s, String reason, boolean wear, boolean snap) {
        ACTIVE.remove(p.getUUID(), s);
        FishingNetwork.clear(p);
        if (!s.hook.isRemoved()) s.hook.discard();
        if (p.fishing == s.hook) p.fishing = null;
        if (wear) {
            boolean creative = p.getAbilities().instabuild;
            if (snap && !creative) {
                if (s.line.power <= s.type.power) Gear.set(s.rod, Gear.Kind.LINE, ItemStack.EMPTY);
                else s.rod.hurtAndBreak(s.rod.getMaxDamage(), p, player -> player.broadcastBreakEvent(InteractionHand.MAIN_HAND));
            } else Gear.wear(s.rod, Gear.Kind.LINE, RelicBalance.wear(1+s.wear,FisherArmor.equipped(p),p.getRandom().nextDouble()), creative);
            Gear.wear(s.rod, Gear.Kind.REEL, RelicBalance.wear(1+s.wear/3,FisherArmor.equipped(p),p.getRandom().nextDouble()), creative);
            Gear.wear(s.rod, Gear.Kind.HOOK, RelicBalance.wear(1,FisherArmor.equipped(p),p.getRandom().nextDouble()), creative);
            if (!s.rod.isEmpty()) s.rod.hurtAndBreak(1 + s.wear / 4, p, player -> player.broadcastBreakEvent(InteractionHand.MAIN_HAND));
            p.getInventory().setChanged();
        }
        p.getCooldowns().addCooldown(s.type, 10);
        if (reason != null) notice(p, reason);
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        int relic=FisherArmor.relic(event.getItemStack());
        if(relic!=0) event.getToolTip().add(Component.translatable("rivercraft.relic.effect."+relic).withStyle(ChatFormatting.GOLD));
        if (event.getItemStack().is(RiverCraft.MOONFIN.get())) event.getToolTip().add(Component.translatable("rivercraft.lore.moonfin").withStyle(ChatFormatting.GRAY));
        if (event.getItemStack().is(RiverCraft.CRYPT_EEL.get())) event.getToolTip().add(Component.translatable("rivercraft.lore.crypt_eel").withStyle(ChatFormatting.GRAY));
        if (event.getItemStack().is(RiverCraft.ABYSS_LANTERN.get())) event.getToolTip().add(Component.translatable("rivercraft.lore.abyss_lantern").withStyle(ChatFormatting.GRAY));
        if (event.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem blockItem && blockItem.getBlock() instanceof PortraitBlock) {
            event.getToolTip().add(Component.translatable("rivercraft.treasure.collectible").withStyle(ChatFormatting.LIGHT_PURPLE));
            event.getToolTip().add(Component.translatable("rivercraft.treasure.display").withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable("rivercraft.gallery.bonus", GalleryBonus.PER_PORTRAIT, GalleryBonus.RADIUS).withStyle(ChatFormatting.GOLD));
            event.getToolTip().add(Component.translatable("rivercraft.gallery.unique").withStyle(ChatFormatting.GRAY));
        }
        if (event.getItemStack().is(RiverCraft.BAN_SCROLL.get())) event.getToolTip().add(Component.translatable("rivercraft.treasure.denied").withStyle(ChatFormatting.RED));
        var tag = event.getItemStack().getTag();
        if (tag != null && tag.contains("rc_weight")) {
            event.getToolTip().add(Component.translatable("rivercraft.weight", String.format(java.util.Locale.ROOT, "%.2f", tag.getDouble("rc_weight"))).withStyle(ChatFormatting.AQUA));
            if (tag.getBoolean("rc_trophy")) event.getToolTip().add(Component.translatable("rivercraft.trophy").withStyle(ChatFormatting.GOLD));
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { clear(event); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) { clear(event); }
    private static void clear(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            Session s = ACTIVE.get(p.getUUID()); if (s != null) finish(p, s, null, false, false);
        }
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) { ACTIVE.clear(); SPOTS.clear(); }
}

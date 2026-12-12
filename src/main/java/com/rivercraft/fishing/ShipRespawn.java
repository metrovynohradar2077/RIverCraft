package com.rivercraft.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/**
 * Persistent per-player ship respawn bindings keyed by a ship's stable ShipId.
 * Never force-loads unloaded chunks; falls back to the player's regular respawn point when unavailable.
 */
final class ShipRespawn extends SavedData {
    private static final String NAME = "rivercraft_ship_respawn";
    private static final Map<UUID, FishingShip> LIVE_SHIPS = new ConcurrentHashMap<>();

    record Binding(UUID shipId, ResourceLocation dimension, BlockPos lastPos, String shipName) {}

    private final Map<UUID, Binding> bindings = new HashMap<>();

    private ShipRespawn() {}

    private static ShipRespawn load(CompoundTag tag) {
        var data = new ShipRespawn();
        ListTag list = tag.getList("Bindings", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            if (!item.hasUUID("Player") || !item.hasUUID("ShipId")) continue;
            var dim = ResourceLocation.tryParse(item.getString("Dimension"));
            if (dim == null) dim = ForgottenOcean.LEVEL.location();
            var pos = item.contains("Pos", 4) ? BlockPos.of(item.getLong("Pos")) : BlockPos.ZERO;
            String name = item.getString("Name");
            data.bindings.put(item.getUUID("Player"), new Binding(item.getUUID("ShipId"), dim, pos, name));
        }
        return data;
    }

    static ShipRespawn get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ShipRespawn::load, ShipRespawn::new, NAME);
    }

    @Override public CompoundTag save(CompoundTag tag) {
        var list = new ListTag();
        for (var entry : bindings.entrySet()) {
            var b = entry.getValue();
            var item = new CompoundTag();
            item.putUUID("Player", entry.getKey());
            item.putUUID("ShipId", b.shipId());
            item.putString("Dimension", b.dimension().toString());
            item.putLong("Pos", b.lastPos().asLong());
            item.putString("Name", b.shipName());
            list.add(item);
        }
        tag.put("Bindings", list);
        return tag;
    }

    Binding get(UUID playerId) { return bindings.get(playerId); }

    static boolean bind(ServerPlayer player, FishingShip ship) {
        if (player.getServer() == null || ship == null || !ship.isAlive() || ship.tier() < 3) return false;
        if (!(ship.level() instanceof ServerLevel shipLevel)) return false;
        register(ship);
        var data = get(player.getServer());
        String shipName = ship.displayNameForRespawn().getString();
        data.bindings.put(player.getUUID(),
            new Binding(ship.shipId(), shipLevel.dimension().location(), ship.blockPosition().immutable(), shipName));
        data.setDirty();
        return true;
    }

    static void clear(ServerPlayer player) {
        if (player.getServer() == null) return;
        var data = get(player.getServer());
        if (data.bindings.remove(player.getUUID()) != null) data.setDirty();
    }

    static void ensureUniqueId(FishingShip ship) {
        if (ship == null || ship.level().isClientSide) return;
        var existing = LIVE_SHIPS.get(ship.shipId());
        if (existing != null && existing != ship && existing.isAlive() && !existing.isRemoved()) {
            ship.regenerateShipId();
        }
    }

    static void register(FishingShip ship) {
        if (ship == null || ship.level().isClientSide || !ship.isAlive() || ship.isRemoved()) return;
        ensureUniqueId(ship);
        LIVE_SHIPS.put(ship.shipId(), ship);
    }

    static void unregister(FishingShip ship) {
        if (ship == null) return;
        UUID id = ship.peekShipId();
        if (id != null) LIVE_SHIPS.remove(id, ship);
    }

    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof FishingShip ship) {
            register(ship);
        }
    }

    static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof FishingShip ship) {
            unregister(ship);
        }
    }

    static void onServerStopped(ServerStoppedEvent event) {
        LIVE_SHIPS.clear();
    }

    static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player && event.getNewSpawn() != null) {
            clear(player);
        }
    }

    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player) {
            applyRespawn(player);
        }
    }

    /** Finds a live ship strictly inside already-loaded chunks (never triggers chunk loading). */
    static FishingShip findLoadedShip(MinecraftServer server, Binding binding) {
        if (binding == null) return null;
        var live = LIVE_SHIPS.get(binding.shipId());
        if (live != null) {
            if (live.isAlive() && !live.isRemoved() && live.level() instanceof ServerLevel sl
                && sl.dimension().location().equals(binding.dimension())
                && sl.getChunkSource().hasChunk(live.chunkPosition().x, live.chunkPosition().z)) {
                return live;
            }
            LIVE_SHIPS.remove(binding.shipId(), live);
        }
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, binding.dimension());
        ServerLevel target = server.getLevel(key);
        if (target == null) return null;
        BlockPos hint = binding.lastPos();
        if (!target.getChunkSource().hasChunk(hint.getX() >> 4, hint.getZ() >> 4)) return null;
        var box = new AABB(hint).inflate(32);
        for (var candidate : target.getEntitiesOfClass(FishingShip.class, box,
            s -> s.isAlive() && !s.isRemoved() && binding.shipId().equals(s.peekShipId()))) {
            LIVE_SHIPS.put(binding.shipId(), candidate);
            return candidate;
        }
        return null;
    }

    /** Teleports a freshly respawned player to their bound ship when available and safe; returns true if used. */
    static boolean applyRespawn(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        var data = get(server);
        var binding = data.bindings.get(player.getUUID());
        if (binding == null) return false;

        var ship = findLoadedShip(server, binding);
        if (ship != null && ship.tier() >= 3 && ship.afloat() && ship.level() instanceof ServerLevel shipLevel
            && OceanMaterials.ocean(shipLevel)) {
            Vec3 spot = ship.respawnSpot(player);
            if (spot != null) {
                BlockPos currentPos = ship.blockPosition().immutable();
                String currentName = ship.displayNameForRespawn().getString();
                if (!currentPos.equals(binding.lastPos()) || !currentName.equals(binding.shipName())) {
                    data.bindings.put(player.getUUID(), new Binding(binding.shipId(), binding.dimension(), currentPos, currentName));
                    data.setDirty();
                }
                player.teleportTo(shipLevel, spot.x, spot.y, spot.z, ship.getYRot(), 0f);
                player.setDeltaMovement(Vec3.ZERO);
                player.resetFallDistance();
                return true;
            }
        }
        player.displayClientMessage(Ships.msg("respawn_fallback"), false);
        return false;
    }
}

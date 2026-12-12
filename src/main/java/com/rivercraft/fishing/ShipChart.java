package com.rivercraft.fishing;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** A bounded chart of terrain surveyed from this vessel. Chunk access never requests generation. */
final class ShipChart {
    static final int LIMIT = 1024, SURVEY_RADIUS = 5, RESOLUTION = 4, CELLS = RESOLUTION*RESOLUTION;
    static final int OPEN = 1, SHOAL = 2, SAND = 3, GROUND = 4, CRAG = 5;
    private final Map<Long,byte[]> tiles = new LinkedHashMap<>();

    void survey(ServerLevel sea, ChunkPos here) {
        // Record the sea immediately around the ship, using only fully loaded chunks.
        for (int r = SURVEY_RADIUS; r >= 0; r--) for (int z = -r; z <= r; z++) for (int x = -r; x <= r; x++) {
            if (Math.max(Math.abs(x),Math.abs(z)) != r) continue;
            int cx = here.x+x, cz = here.z+z;
            long key = ChunkPos.asLong(cx,cz);
            if (tiles.containsKey(key)) continue;
            var chunk = sea.getChunkSource().getChunkNow(cx,cz);
            if (chunk == null) continue;
            var cells = new byte[CELLS];
            var pos = new BlockPos.MutableBlockPos();
            for (int j = 0; j < RESOLUTION; j++) for (int i = 0; i < RESOLUTION; i++) {
                int dx = i*4+2, dz = j*4+2;
                int surface = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,dx,dz);
                var state = chunk.getBlockState(pos.set(cx*16+dx,surface,cz*16+dz));
                int code;
                if (state.getFluidState().is(FluidTags.WATER)) {
                    int bottom = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR,dx,dz);
                    code = surface-bottom < 6 ? SHOAL : OPEN;
                } else {
                    code = state.is(BlockTags.SAND) || surface <= sea.getSeaLevel()+2 ? SAND
                        : surface >= sea.getSeaLevel()+19 ? CRAG : GROUND;
                }
                cells[j*RESOLUTION+i] = (byte)code;
            }
            put(key,cells);
        }
    }

    private void put(long key,byte[] cells) {
        if (cells.length != CELLS) return;
        if (!tiles.containsKey(key) && tiles.size() >= LIMIT) tiles.remove(tiles.keySet().iterator().next());
        tiles.put(key,cells);
    }

    Map<Long,byte[]> tiles() { return java.util.Collections.unmodifiableMap(tiles); }

    void save(CompoundTag tag) {
        var list = new ListTag();
        tiles.forEach((key,cells)->{
            var entry = new CompoundTag();
            entry.putLong("Chunk",key);
            entry.putByteArray("Cells",cells);
            list.add(entry);
        });
        tag.put("Chart",list);
    }

    void load(CompoundTag tag) {
        tiles.clear();
        var list = tag.getList("Chart",10);
        for (int i = 0; i < Math.min(list.size(),LIMIT); i++) {
            var entry = list.getCompound(i);
            put(entry.getLong("Chunk"),entry.getByteArray("Cells"));
        }
    }

    void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(tiles.size());
        tiles.forEach((key,cells)->{buf.writeLong(key);buf.writeBytes(cells);});
    }

    void decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > LIMIT) throw new IllegalArgumentException("Invalid ship chart size");
        tiles.clear();
        for (int i = 0; i < size; i++) {
            long key = buf.readLong();
            var cells = new byte[CELLS];
            buf.readBytes(cells);
            put(key,cells);
        }
    }
}

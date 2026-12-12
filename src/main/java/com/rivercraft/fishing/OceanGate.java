package com.rivercraft.fishing;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;

final class OceanGate extends Block {
    OceanGate() { super(Properties.copy(Blocks.OBSIDIAN).lightLevel(state -> 11)); }

    /** Persistent registry of portal links and the shared starter gate so re-entry is strictly idempotent. */
    static final class PortalData extends SavedData {
        private static final String NAME = "rivercraft_ocean_portals";
        private BlockPos startGate;
        private final Map<Long, Long> links = new HashMap<>();

        private PortalData() {}

        private static PortalData load(CompoundTag tag) {
            var data = new PortalData();
            if (tag.contains("StartGate", 4)) data.startGate = BlockPos.of(tag.getLong("StartGate"));
            ListTag list = tag.getList("Links", 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                if (entry.contains("From", 4) && entry.contains("To", 4)) {
                    data.links.put(entry.getLong("From"), entry.getLong("To"));
                }
            }
            return data;
        }

        static PortalData get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(PortalData::load, PortalData::new, NAME);
        }

        @Override public CompoundTag save(CompoundTag tag) {
            if (startGate != null) tag.putLong("StartGate", startGate.asLong());
            var list = new ListTag();
            for (var entry : links.entrySet()) {
                var item = new CompoundTag();
                item.putLong("From", entry.getKey());
                item.putLong("To", entry.getValue());
                list.add(item);
            }
            tag.put("Links", list);
            return tag;
        }

        BlockPos startGate() { return startGate; }
        void setStartGate(BlockPos pos) {
            if (pos == null) return;
            var imm = pos.immutable();
            if (!imm.equals(startGate)) { startGate = imm; setDirty(); }
        }
        void clearStartGate() { if (startGate != null) { startGate = null; setDirty(); } }

        BlockPos link(BlockPos overworldPos) {
            Long value = links.get(overworldPos.asLong());
            return value == null ? null : BlockPos.of(value);
        }
        void link(BlockPos overworldPos, BlockPos oceanPos) {
            long key = overworldPos.asLong(), value = oceanPos.asLong();
            Long prev = links.put(key, value);
            if (prev == null || prev != value) setDirty();
        }
        void unlink(BlockPos overworldPos) {
            if (links.remove(overworldPos.asLong()) != null) setDirty();
        }
        void relinkTarget(BlockPos oldTarget, BlockPos newTarget) {
            long oldVal = oldTarget.asLong(), newVal = newTarget.asLong();
            boolean changed = false;
            for (var entry : links.entrySet()) {
                if (entry.getValue() == oldVal) { entry.setValue(newVal); changed = true; }
            }
            if (changed) setDirty();
        }
    }

    static final class Heart extends Item {
        Heart() { super(new Properties().rarity(Rarity.EPIC).stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,Level level,java.util.List<net.minecraft.network.chat.Component> lines,TooltipFlag flag){
            lines.add(net.minecraft.network.chat.Component.translatable("rivercraft.heart.use"));
            lines.add(net.minecraft.network.chat.Component.translatable("rivercraft.heart.creative").withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        public InteractionResult useOn(UseOnContext ctx) {
            Level level = ctx.getLevel();
            BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            var player=ctx.getPlayer();
            if(player==null)return InteractionResult.FAIL;
            var base=level.getBlockState(ctx.getClickedPos());
            boolean creativeBase=player.isCreative() && ctx.getClickedFace()==Direction.UP
                && base.isFaceSturdy(level,ctx.getClickedPos(),Direction.UP);
            if (level.dimension()!=Level.OVERWORLD || !(base.is(Blocks.CRYING_OBSIDIAN) || creativeBase)
                || !level.isEmptyBlock(pos) || level.isOutsideBuildHeight(pos) || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,ctx.getClickedFace(),ctx.getItemInHand())){
                if(player instanceof ServerPlayer server)server.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("rivercraft.heart.use"),true);
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide && level.setBlockAndUpdate(pos,ForgottenOcean.GATE.get().defaultBlockState())) {
                if (!ctx.getPlayer().isCreative()) ctx.getItemInHand().shrink(1);
                level.playSound(null,pos,ForgottenOcean.OPEN.get(),SoundSource.BLOCKS,.7f,.65f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** True when the ocean chunk was generated or saved earlier, so legacy saves keep their gates. */
    private static boolean explored(ServerLevel level,BlockPos pos){
        var source=level.getChunkSource();
        if(source.hasChunk(pos.getX()>>4,pos.getZ()>>4))return true;
        try{return source.chunkMap.read(new net.minecraft.world.level.ChunkPos(pos)).join().isPresent();}
        catch(RuntimeException failure){return false;}
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        if (!level.getFluidState(pos).isEmpty()) return false;
        var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS);
    }

    private static boolean solidDryFloor(ServerLevel level, BlockPos floor, Block gateBlock) {
        if (floor.getY() < level.getMinBuildHeight() || floor.getY() + 2 >= level.getMaxBuildHeight()
            || !level.getWorldBorder().isWithinBounds(floor)) return false;
        var state = level.getBlockState(floor);
        if (state.is(gateBlock)) return true;
        return state.isFaceSturdy(level, floor, Direction.UP) && level.getFluidState(floor).isEmpty()
            && !state.is(net.minecraft.tags.BlockTags.LOGS) && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS);
    }

    /** Safe standing position on or immediately beside an existing gate block (even under a roof). */
    private BlockPos standSpot(ServerLevel dest, BlockPos gate) {
        BlockPos top = gate.above();
        if (passable(dest, top) && passable(dest, top.above())) return top;
        for (int dy = -1; dy <= 2; dy++) {
            for (int r = 1; r <= 3; r++) {
                for (BlockPos col : BlockPos.spiralAround(gate, r, Direction.EAST, Direction.SOUTH)) {
                    BlockPos feet = new BlockPos(col.getX(), gate.getY() + dy, col.getZ());
                    if (solidDryFloor(dest, feet.below(), this) && passable(dest, feet) && passable(dest, feet.above())) {
                        return feet;
                    }
                }
            }
        }
        return null;
    }

    /** Scans loaded/checked area for an existing OceanGate block (including inside roofed structures). */
    private BlockPos findExistingGate(ServerLevel dest, BlockPos center, int radius, int minY, int maxY) {
        int lo = Math.max(dest.getMinBuildHeight(), minY);
        int hi = Math.min(dest.getMaxBuildHeight() - 3, maxY);
        BlockPos best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        var cursor = new BlockPos.MutableBlockPos();
        for (BlockPos col : BlockPos.spiralAround(center, radius, Direction.EAST, Direction.SOUTH)) {
            if (!dest.getWorldBorder().isWithinBounds(col)) continue;
            dest.getChunkAt(col);
            for (int y = lo; y <= hi; y++) {
                cursor.set(col.getX(), y, col.getZ());
                if (dest.getBlockState(cursor).is(this)) {
                    double d = cursor.distSqr(center);
                    if (d < bestDist) { bestDist = d; best = cursor.immutable(); }
                }
            }
        }
        return best;
    }

    private static final int STARTER_GATE_SCAN_RADIUS = 48;

    /** Safely removes accidental duplicate starter-island gates in legacy saves without touching player-built shrines. */
    static int deduplicateStarterGates(ServerLevel dest, BlockPos canonical, PortalData data) {
        if (canonical == null) return 0;
        Block gateBlock = ForgottenOcean.GATE.get();
        BlockPos startAnchor = new BlockPos(OceanLayout.START_LANDING[0], dest.getSeaLevel(), OceanLayout.START_LANDING[1]);
        if (!dest.getWorldBorder().isWithinBounds(startAnchor)) startAnchor = canonical;
        int lo = Math.max(dest.getMinBuildHeight(), dest.getSeaLevel() - 4);
        int hi = Math.min(dest.getMaxBuildHeight() - 3, dest.getSeaLevel() + 48);
        int removed = 0;
        var cursor = new BlockPos.MutableBlockPos();
        for (int dx = -STARTER_GATE_SCAN_RADIUS; dx <= STARTER_GATE_SCAN_RADIUS; dx++) {
            for (int dz = -STARTER_GATE_SCAN_RADIUS; dz <= STARTER_GATE_SCAN_RADIUS; dz++) {
                int x = startAnchor.getX() + dx, z = startAnchor.getZ() + dz;
                if (!dest.hasChunk(x >> 4, z >> 4)) continue;
                for (int y = lo; y <= hi; y++) {
                    cursor.set(x, y, z);
                    if (cursor.equals(canonical) || !dest.getBlockState(cursor).is(gateBlock)) continue;
                    // Never remove a gate that a player surrounded with constructed building blocks.
                    if (isPlayerConstructedShrine(dest, cursor)) continue;
                    BlockPos dup = cursor.immutable();
                    dest.setBlockAndUpdate(dup, Blocks.AIR.defaultBlockState());
                    data.relinkTarget(dup, canonical);
                    removed++;
                }
            }
        }
        return removed;
    }

    private static boolean isPlayerConstructedShrine(ServerLevel level, BlockPos gate) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState adj = level.getBlockState(gate.relative(dir));
            if (adj.isAir() || adj.canBeReplaced() || !adj.getFluidState().isEmpty()) continue;
            if (isNaturalGateSurround(adj)) continue;
            return true;
        }
        BlockState below = level.getBlockState(gate.below());
        return !below.isAir() && !isNaturalGateSurround(below) && !below.is(OceanMaterials.material("tideworn_slate"));
    }

    private static boolean isNaturalGateSurround(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
            || state.is(Blocks.SAND) || state.is(Blocks.SANDSTONE) || state.is(Blocks.STONE)
            || state.is(Blocks.DEEPSLATE) || state.is(Blocks.MOSSY_COBBLESTONE)
            || state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES)
            || state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.is(OceanMaterials.REED.get());
    }

    private InteractionResult arrive(ServerPlayer traveller, ServerLevel dest, BlockPos originGate, BlockPos destGate, BlockPos feet, boolean returning) {
        // Pre-load the surrounding 3x3 chunk area before teleporting so terrain and heightmaps are ready on arrival.
        CampaignCities.preloadArea(dest, destGate, 1);
        BlockPos safeFeet = feet;
        if (!returning) {
            traveller.getPersistentData().putLong("rc_ocean_origin", originGate.asLong());
            int x = OceanLayout.START_LANDING[0], z = OceanLayout.START_LANDING[1];
            if (Math.abs(destGate.getX() - x) <= STARTER_GATE_SCAN_RADIUS && Math.abs(destGate.getZ() - z) <= STARTER_GATE_SCAN_RADIUS) {
                traveller.getPersistentData().putLong("rc_ocean_landing", destGate.asLong());
                deduplicateStarterGates(dest, destGate, PortalData.get(traveller.server));
            }
            // Prepare the starter site BEFORE the single dimension teleport so terrain never shifts under the player afterwards.
            CampaignCities.prepareStarterBeforeArrival(dest, traveller, destGate);
            BlockPos verified = standSpot(dest, destGate);
            if (verified != null) safeFeet = verified;
        }
        // Single authoritative dimension teleport with zero intermediate hops.
        traveller.teleportTo(dest, safeFeet.getX() + .5, safeFeet.getY(), safeFeet.getZ() + .5, traveller.getYRot(), 0);
        traveller.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        traveller.resetFallDistance();
        dest.playSound(null, safeFeet, SoundEvents.CONDUIT_ACTIVATE, SoundSource.BLOCKS, 1, .75f);
        return InteractionResult.CONSUME;
    }

    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        if (!(player instanceof ServerPlayer traveller)) return InteractionResult.SUCCESS;
        boolean returning = level.dimension()==ForgottenOcean.LEVEL;
        ServerLevel dest = traveller.server.getLevel(returning ? Level.OVERWORLD : ForgottenOcean.LEVEL);
        if (dest==null) return InteractionResult.FAIL;

        if (returning) {
            BlockPos anchor = traveller.getPersistentData().contains("rc_ocean_origin")
                ? BlockPos.of(traveller.getPersistentData().getLong("rc_ocean_origin")) : pos;
            if (!dest.getWorldBorder().isWithinBounds(anchor)) anchor = dest.getSharedSpawnPos();
            dest.getChunkAt(anchor);
            if (dest.getBlockState(anchor).is(this)) {
                BlockPos feet = standSpot(dest, anchor);
                if (feet != null) return arrive(traveller, dest, pos, anchor, feet, true);
            }
            BlockPos nearby = findExistingGate(dest, anchor, 6, anchor.getY() - 16, anchor.getY() + 16);
            if (nearby != null) {
                BlockPos feet = standSpot(dest, nearby);
                if (feet != null) return arrive(traveller, dest, pos, nearby, feet, true);
            }
            for (BlockPos column : BlockPos.spiralAround(anchor, 5, Direction.EAST, Direction.SOUTH)) {
                if (!dest.getWorldBorder().isWithinBounds(column)) continue;
                dest.getChunkAt(column);
                BlockPos floor = dest.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
                if (!solidDryFloor(dest, floor, this)) continue;
                BlockPos feet = floor.above();
                if (passable(dest, feet) && passable(dest, feet.above())) {
                    return arrive(traveller, dest, pos, floor, feet, true);
                }
            }
            traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
            return InteractionResult.FAIL;
        }

        // Entering Forgotten Ocean: reuse persisted link or any existing gate BEFORE creating a new one.
        var data = PortalData.get(traveller.server);
        BlockPos linked = data.link(pos);
        if (linked != null && dest.getWorldBorder().isWithinBounds(linked)) {
            dest.getChunkAt(linked);
            if (dest.getBlockState(linked).is(this)) {
                BlockPos feet = standSpot(dest, linked);
                if (feet != null) return arrive(traveller, dest, pos, linked, feet, false);
                // The linked gate exists but is obstructed: never spawn a duplicate gate.
                traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
                return InteractionResult.FAIL;
            } else {
                data.unlink(pos);
            }
        }

        BlockPos savedStart = data.startGate();
        if (savedStart != null && dest.getWorldBorder().isWithinBounds(savedStart)) {
            dest.getChunkAt(savedStart);
            if (dest.getBlockState(savedStart).is(this)) {
                BlockPos feet = standSpot(dest, savedStart);
                if (feet != null) {
                    data.link(pos, savedStart);
                    return arrive(traveller, dest, pos, savedStart, feet, false);
                }
                traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
                return InteractionResult.FAIL;
            } else {
                data.clearStartGate();
            }
        }

        // Legacy worlds: if the matching coordinates were already explored and already hold a gate, link it.
        if (explored(dest, pos) && dest.getWorldBorder().isWithinBounds(pos)) {
            BlockPos legacy = findExistingGate(dest, pos, 8, dest.getMinBuildHeight(), dest.getMaxBuildHeight() - 3);
            if (legacy != null) {
                BlockPos feet = standSpot(dest, legacy);
                if (feet != null) {
                    data.link(pos, legacy);
                    return arrive(traveller, dest, pos, legacy, feet, false);
                }
                traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
                return InteractionResult.FAIL;
            }
        }

        // Check across the entire starter island (radius 48) for any existing gate before ever creating one.
        BlockPos startAnchor = new BlockPos(OceanLayout.START_LANDING[0], dest.getSeaLevel(), OceanLayout.START_LANDING[1]);
        if (!dest.getWorldBorder().isWithinBounds(startAnchor)) startAnchor = dest.getSharedSpawnPos();
        BlockPos existingStart = findExistingGate(dest, startAnchor, STARTER_GATE_SCAN_RADIUS, dest.getSeaLevel() - 4, dest.getSeaLevel() + 48);
        if (existingStart != null) {
            BlockPos feet = standSpot(dest, existingStart);
            if (feet != null) {
                data.setStartGate(existingStart);
                data.link(pos, existingStart);
                return arrive(traveller, dest, pos, existingStart, feet, false);
            }
            traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
            return InteractionResult.FAIL;
        }

        // First-ever entry into this world's ocean (or all prior gates were broken): create exactly one gate.
        for (BlockPos column : BlockPos.spiralAround(startAnchor, 8, Direction.EAST, Direction.SOUTH)) {
            if (!dest.getWorldBorder().isWithinBounds(column)) continue;
            dest.getChunkAt(column);
            BlockPos floor = dest.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
            if (!solidDryFloor(dest, floor, this)) continue;
            BlockPos gatePos = floor.above();
            if (!dest.isEmptyBlock(gatePos) || !dest.isEmptyBlock(gatePos.above()) || !dest.isEmptyBlock(gatePos.above(2))) continue;
            if (!dest.setBlockAndUpdate(gatePos, defaultBlockState())) continue;
            data.setStartGate(gatePos);
            data.link(pos, gatePos);
            return arrive(traveller, dest, pos, gatePos, gatePos.above(), false);
        }

        traveller.displayClientMessage(net.minecraft.network.chat.Component.translatable("rivercraft.gate.blocked"), true);
        return InteractionResult.FAIL;
    }

    public void animateTick(BlockState state,Level level,BlockPos pos,net.minecraft.util.RandomSource random) {
        level.addParticle(ForgottenOcean.MOTE.get(),pos.getX()+random.nextDouble(),pos.getY()+1.1,pos.getZ()+random.nextDouble(),0,.035,0);
    }
}

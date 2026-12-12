package com.rivercraft.fishing;

import java.util.LinkedHashMap;
import net.minecraft.core.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.util.RandomSource;

/** Ocean vegetation and small surface deposits. */
final class IslandGrowth extends Feature<NoneFeatureConfiguration> {
    enum Kind { TREE, REEDS, STONES, CRYSTALS }

    private final Kind kind;

    IslandGrowth(Kind kind) {
        super(NoneFeatureConfiguration.CODEC);
        this.kind = kind;
    }

    static boolean ground(BlockState ground, BlockGetter level, BlockPos pos){
        return ground.isFaceSturdy(level,pos,Direction.UP) && ground.getFluidState().isEmpty()
            && !ground.is(OceanMaterials.LOG.get()) && !ground.is(OceanMaterials.LEAVES.get());
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx){
        var level=ctx.level();
        var origin=ctx.origin();
        var random=ctx.random();
        if(!OceanMaterials.ocean(level.getLevel()) || !ground(level.getBlockState(origin.below()),level,origin.below()))return false;
        if (ctx.topFeature().isPresent()) {
            double cover = coverage(level.getSeed(), origin);
            double chance = switch (kind) {
                case TREE -> (origin.getY() < 68 ? .42 : 1) * cover;
                case REEDS -> Math.max(.12, .84 - cover) * (origin.getY() <= 74 ? 1 : .55);
                case STONES -> origin.getY() <= 68 ? .13 : .73;
                case CRYSTALS -> .8;
            };
            if (random.nextDouble() >= chance) return false;
        }
        if(kind == Kind.REEDS){
            boolean placed=false;
            var reed=OceanMaterials.REED.get().defaultBlockState();
            for(int i=0;i<8;i++){
                var pos=origin.offset(random.nextInt(5)-2,random.nextInt(3)-1,random.nextInt(5)-2);
                if(level.isEmptyBlock(pos) && reed.canSurvive(level,pos)){level.setBlock(pos,reed,2);placed=true;}
            }
            return placed;
        }
        if (kind == Kind.STONES) {
            var slab = Blocks.ANDESITE_SLAB.defaultBlockState();
            if (origin.getY() <= OceanLayout.WATER_TOP + 1 || !level.isEmptyBlock(origin)) return false;
            var cluster = new java.util.ArrayList<BlockPos>();
            for (var direction : Direction.Plane.HORIZONTAL) {
                var side = origin.relative(direction);
                if (level.isEmptyBlock(side) && ground(level.getBlockState(side.below()),level,side.below())
                    && random.nextInt(4) != 0) cluster.add(side);
            }
            if (cluster.isEmpty()) return false;
            boolean beach = level.getBlockState(origin.below()).is(Blocks.SAND);
            level.setBlock(origin,beach ? slab : Blocks.ANDESITE.defaultBlockState(),2);
            for (var side : cluster) level.setBlock(side,slab,2);
            return true;
        }
        if (kind == Kind.CRYSTALS) {
            var stone = OceanMaterials.CRYSTAL.get().defaultBlockState();
            boolean placed = false;
            for (int i = 0; i < 7; i++) {
                var pos = origin.offset(random.nextInt(5) - 2, random.nextInt(3) - 1, random.nextInt(5) - 2);
                if (pos.getY() <= OceanLayout.WATER_TOP + 1 || !level.isEmptyBlock(pos)
                    || !ground(level.getBlockState(pos.below()), level, pos.below())) continue;
                placed |= level.setBlock(pos, stone, 2);
            }
            return placed;
        }

        var blocks = tree(origin, random);
        for(var pos:blocks.keySet()){
            var state=level.getBlockState(pos);
            if(level.isOutsideBuildHeight(pos) || !state.getFluidState().isEmpty()
                || !(state.isAir() || state.is(OceanMaterials.LEAVES.get())))return false;
        }
        blocks.forEach((pos,state)->level.setBlock(pos,state,2));
        return true;
    }

    static double coverage(long seed, BlockPos pos) {
        double stand = OceanLayout.value(seed ^ 0xE47F2L, pos.getX() / 35.0, pos.getZ() / 35.0);
        double cluster = OceanLayout.value(seed ^ 0x5367L, pos.getX() / 13.0, pos.getZ() / 13.0);
        return Math.max(.035, Math.min(.98, .42 + .62 * stand + .24 * cluster));
    }

    private static LinkedHashMap<BlockPos, BlockState> tree(BlockPos origin, RandomSource random) {
        var blocks=new LinkedHashMap<BlockPos,BlockState>();
        var wood=OceanMaterials.LOG.get().defaultBlockState();
        var leaves=OceanMaterials.LEAVES.get().defaultBlockState().setValue(LeavesBlock.DISTANCE,2);
        int height = 4 + random.nextInt(6);
        var fork = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        var second = random.nextBoolean() ? fork.getOpposite() : fork.getClockWise();
        for (int y = 0; y <= height; y++) blocks.put(origin.above(y), wood);
        for (var arm : new Direction[]{fork, second}) {
            var horizontal = wood.setValue(RotatedPillarBlock.AXIS, arm.getAxis());
            var branch = origin.above(height - 1 - random.nextInt(3)).relative(arm);
            blocks.put(branch, horizontal);
            int rise = 1 + random.nextInt(3);
            for (int y = 1; y <= rise; y++) blocks.put(branch.above(y), wood);
            var crown = branch.above(rise).relative(arm);
            blocks.put(crown, horizontal);
            int radius = height > 6 ? 2 : 1;
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
                if (Math.abs(x) + Math.abs(z) <= radius + 1) blocks.putIfAbsent(crown.offset(x, 1, z), leaves);
                if (Math.abs(x) + Math.abs(z) <= 1) {
                    blocks.putIfAbsent(crown.offset(x, 2, z), leaves);
                    blocks.putIfAbsent(crown.offset(x, -1, z), leaves);
                }
            }
        }
        blocks.putIfAbsent(origin.above(height + 1), leaves);
        return blocks;
    }
}

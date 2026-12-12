package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/** Server-only, bounded scan of loaded blocks. A block type contributes at most once. */
public final class GalleryScanner {
    private GalleryScanner() {}
    public static int nearby(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos origin = player.blockPosition();
        int r = GalleryBonus.RADIUS;
        int mask = 0;
        Block[] portraits = new Block[GalleryBonus.PORTRAIT_COUNT];
        for (int i = 0; i < portraits.length; i++) {
            if (RiverCraft.portraitAt(i) instanceof BlockItem item) portraits[i] = item.getBlock();
        }
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-r,-r,-r), origin.offset(r,r,r))) {
            if (!GalleryBonus.inRange(pos.getX()+.5-player.getX(), pos.getY()+.5-player.getY(), pos.getZ()+.5-player.getZ())) continue;
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) continue;
            Block block = level.getBlockState(pos).getBlock();
            if (!(block instanceof PortraitBlock)) continue;
            for (int i = 0; i < portraits.length; i++) {
                if (block == portraits[i]) { mask = GalleryBonus.add(mask,i); break; }
            }
            if (GalleryBonus.count(mask) == GalleryBonus.PORTRAIT_COUNT) break;
        }
        if(OceanMaterials.ocean(level))for(FishingShip ship:level.getEntitiesOfClass(FishingShip.class,player.getBoundingBox().inflate(r),s->s.tier()>=3 && s.distanceToSqr(player)<=r*r)){
            for(int i=0;i<16;i++){
                int index=ship.frame(i);
                if(index>=0)mask=GalleryBonus.add(mask,index);
            }
        }
        return mask;
    }
}

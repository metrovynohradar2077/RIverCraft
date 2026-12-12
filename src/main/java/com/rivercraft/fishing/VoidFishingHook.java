package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A normal-looking bobber which anchors over an unobstructed column of End void. */
public final class VoidFishingHook extends FishingHook {
    private Vec3 anchor;
    public VoidFishingHook(Player owner, Level level) { super(owner, level, 0, 0); }
    public static boolean openVoid(Level level, BlockPos pos) {
        if (!level.dimension().equals(Level.END) || pos.getY() < level.getMinBuildHeight()+2 || !level.hasChunkAt(pos)) return false;
        BlockPos.MutableBlockPos test = pos.mutable();
        for (int y=pos.getY(); y>=level.getMinBuildHeight(); y--) {
            test.setY(y);
            if (!level.getFluidState(test).isEmpty() || !level.getBlockState(test).getCollisionShape(level,test).isEmpty()) return false;
        }
        return true;
    }
    public boolean anchored() { return anchor != null && !isRemoved(); }
    @Override public void tick() {
        if (anchor == null) {
            super.tick();
            Player owner = getPlayerOwner();
            if (isRemoved() || owner == null) return;
            double dx=getX()-owner.getX(), dz=getZ()-owner.getZ();
            if (dx*dx+dz*dz >= 16 && getHookedIn()==null && openVoid(level(),blockPosition())) {
                anchor=position(); setNoGravity(true);
            }
        }
        if (anchor != null) {
            // Revalidate if blocks are placed under the float, without scanning every tick.
            if (tickCount%10==0 && !openVoid(level(),blockPosition())) { discard(); return; }
            setDeltaMovement(Vec3.ZERO); setPos(anchor.x,anchor.y,anchor.z);
        }
    }
    public static void clientPin(FishingHook hook) {
        if (hook.isNoGravity()) hook.setDeltaMovement(Vec3.ZERO);
    }
}

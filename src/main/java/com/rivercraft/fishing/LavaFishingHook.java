package com.rivercraft.fishing;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
/** Server-side lava float, retaining the vanilla fishing-hook entity type and line renderer. */
public final class LavaFishingHook extends FishingHook {
    private BlockPos anchor;
    public LavaFishingHook(Player owner, Level level) { super(owner, level, 0, 0); }
    @Override public boolean fireImmune() { return true; }
    public static BlockPos lavaAt(FishingHook hook) {
        Level level = hook.level(); BlockPos pos = hook.blockPosition();
        for (BlockPos test : new BlockPos[]{pos, pos.below()}) {
            var fluid = level.getFluidState(test);
            if (fluid.is(FluidTags.LAVA) && hook.getY() <= test.getY()+fluid.getHeight(level,test)+.16 && hook.getY() >= test.getY()-.1) return test.immutable();
        }
        return null;
    }
    public boolean anchored() { return anchor != null && level().getFluidState(anchor).is(FluidTags.LAVA); }
    private static void pin(FishingHook hook, BlockPos pos) {
        var fluid = hook.level().getFluidState(pos);
        hook.setNoGravity(true);
        hook.setDeltaMovement(Vec3.ZERO);
        hook.setPos(hook.getX(), pos.getY()+fluid.getHeight(hook.level(),pos)+.025, hook.getZ());
    }
    @Override public void tick() {
        if (anchor == null) {
            anchor = lavaAt(this);
            if (anchor == null) { super.tick(); if (isRemoved()) return; anchor = lavaAt(this); }
        }
        if (anchor != null) {
            if (!anchored()) { discard(); return; }
            pin(this, anchor);
        }
    }
    /** Vanilla client hook uses the same visual surface position. */
    public static void clientPin(FishingHook hook) {
        BlockPos pos = lavaAt(hook);
        if (pos != null) pin(hook,pos);
    }
}

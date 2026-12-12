package com.rivercraft.fishing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public final class Gear {
    public enum Kind { REEL, LINE, HOOK, BAIT, FEED }
    private Gear() {}
    public static ItemStack get(ItemStack rod, Kind kind) {
        if (rod.getTag() == null || !rod.getTag().contains("rc_" + kind.name(), 10)) return ItemStack.EMPTY;
        ItemStack stack = ItemStack.of(rod.getTag().getCompound("rc_" + kind.name()));
        return accepts(kind, stack) ? stack : ItemStack.EMPTY;
    }
    public static boolean accepts(Kind kind, ItemStack stack) {
        return stack.getItem() instanceof GearItem item && item.kind == kind;
    }
    public static void set(ItemStack rod, Kind kind, ItemStack stack) {
        String key = "rc_" + kind.name();
        if (stack.isEmpty()) rod.getOrCreateTag().remove(key);
        else if (accepts(kind, stack)) rod.getOrCreateTag().put(key, stack.save(new CompoundTag()));
    }
    public static GearItem item(ItemStack rod, Kind kind) {
        return get(rod, kind).getItem() instanceof GearItem item ? item : null;
    }
    public static boolean consume(ItemStack rod, Kind kind, boolean creative) {
        ItemStack stack = get(rod, kind);
        if (stack.isEmpty()) return false;
        if (!creative) { stack.shrink(1); set(rod, kind, stack); }
        return true;
    }
    public static boolean wear(ItemStack rod, Kind kind, int amount, boolean creative) {
        ItemStack stack = get(rod, kind);
        if (stack.isEmpty() || creative || !stack.isDamageableItem()) return false;
        int damage = stack.getDamageValue() + amount;
        if (damage >= stack.getMaxDamage()) { set(rod, kind, ItemStack.EMPTY); return true; }
        stack.setDamageValue(damage); set(rod, kind, stack); return false;
    }
}

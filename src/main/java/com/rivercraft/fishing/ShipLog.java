package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Persistent expedition data, included in both entity saves and the packing ledger. */
final class ShipLog {
    static final int MAX_POINTS = 8;
    double distance, totalKg;
    long sailingTicks, fish, repairs;
    ItemStack largest = ItemStack.EMPTY, rarest = ItemStack.EMPTY;
    private final List<BlockPos> points = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    int selected = -1;

    void travel(Vec3 before, Vec3 after, boolean sailing) {
        double blocks = after.subtract(before).horizontalDistance();
        if (!sailing || blocks < .004 || blocks > 1.8) return;
        distance += blocks;
        sailingTicks++;
    }

    static double weight(ItemStack fish) {
        double weight = fish.getTag() == null ? 0 : fish.getTag().getDouble("rc_weight");
        return Double.isFinite(weight) && weight > 0 ? weight : 0;
    }

    void catchFish(ItemStack stack) {
        fish++;
        totalKg += weight(stack);
        if (largest.isEmpty() || weight(stack) > weight(largest)) largest = stack.copyWithCount(1);
        if (rarest.isEmpty() || stack.getRarity().ordinal() > rarest.getRarity().ordinal()
            || stack.getRarity() == rarest.getRarity() && weight(stack) > weight(rarest)) rarest = stack.copyWithCount(1);
    }

    List<BlockPos> points() { return List.copyOf(points); }
    List<String> labels() { return List.copyOf(labels); }
    BlockPos destination() { return selected < 0 ? null : points.get(selected); }
    boolean mark(BlockPos position) {
        int index = points.indexOf(position);
        if (index < 0) {
            if (points.size() >= MAX_POINTS) return false;
            index = points.size();
            points.add(position.immutable());
            labels.add("");
        }
        selected = index;
        return true;
    }
    boolean choose(int index) {
        if (index < 0 || index >= points.size()) return false;
        selected = index;
        return true;
    }
    boolean forget() {
        if (selected < 0) return false;
        points.remove(selected);
        labels.remove(selected);
        selected = Math.min(selected,points.size()-1);
        return true;
    }

    boolean rename(int index,String label) {
        if (index < 0 || index >= labels.size()) return false;
        labels.set(index,net.minecraft.SharedConstants.filterText(label).strip());
        return true;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putDouble("Distance",distance);
        tag.putDouble("Weight",totalKg);
        tag.putLong("Time",sailingTicks);
        tag.putLong("Fish",fish);
        tag.putLong("Repairs",repairs);
        tag.put("Largest",largest.save(new CompoundTag()));
        tag.put("Rarest",rarest.save(new CompoundTag()));
        var list = new ListTag();
        for (int i = 0; i < points.size(); i++) {
            var point = new CompoundTag();
            point.putLong("Pos",points.get(i).asLong());
            if (!labels.get(i).isEmpty()) point.putString("Label",labels.get(i));
            list.add(point);
        }
        tag.put("Points",list);
        tag.putInt("Selected",selected);
        return tag;
    }

    void load(CompoundTag tag) {
        distance = tag.getDouble("Distance");
        totalKg = tag.getDouble("Weight");
        sailingTicks = tag.getLong("Time");
        fish = tag.getLong("Fish");
        repairs = tag.getLong("Repairs");
        largest = ItemStack.of(tag.getCompound("Largest"));
        rarest = ItemStack.of(tag.getCompound("Rarest"));
        points.clear();
        labels.clear();
        var list = tag.getList("Points",10);
        for (int i = 0; i < Math.min(MAX_POINTS,list.size()); i++) {
            points.add(BlockPos.of(list.getCompound(i).getLong("Pos")));
            String label = list.getCompound(i).getString("Label");
            labels.add("");
            rename(i,label.substring(0,Math.min(32,label.length())));
        }
        selected = -1;
        if (tag.contains("Selected")) choose(tag.getInt("Selected"));
    }
}

package com.rivercraft.fishing;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class OceanHeartRecipe extends CustomRecipe {
    OceanHeartRecipe(ResourceLocation id, CraftingBookCategory category) { super(id,category); }
    public boolean matches(CraftingContainer grid, Level level) {
        java.util.Set<Item> required = new java.util.HashSet<>(java.util.List.of(RiverCraft.TROPHY_WATER.get(),RiverCraft.TROPHY_LAVA.get(),RiverCraft.TROPHY_VOID.get(),RiverCraft.PEARL.get(),RiverCraft.ASTRAL_LEVIATHAN.get()));
        int obsidian = 0;
        for (int i=0;i<grid.getContainerSize();i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.is(Items.CRYING_OBSIDIAN)) { obsidian++; continue; }
            if (!required.remove(stack.getItem())) return false;
            if (stack.is(RiverCraft.ASTRAL_LEVIATHAN.get()) && !(stack.hasTag() && stack.getTag().getBoolean("rc_trophy") && stack.getTag().getDouble("rc_weight") >= 26.6)) return false;
        }
        return obsidian==4 && required.isEmpty();
    }
    public boolean canCraftInDimensions(int w,int h) { return w*h==9; }
    public ItemStack assemble(CraftingContainer grid, RegistryAccess access) { return new ItemStack(ForgottenOcean.HEART.get()); }
    public RecipeSerializer<?> getSerializer() { return ForgottenOcean.RECIPE.get(); }
}

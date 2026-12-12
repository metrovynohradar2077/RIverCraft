package com.rivercraft.fishing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.NonNullList;

/** The galley owns one server inventory, shared by every open menu. */
final class ShipGalley extends SimpleContainer {
    static final int INGREDIENTS = 5, FUEL = 5, RESULT = 6, SIZE = 7;
    private static final java.util.Set<String> DISHES = java.util.Set.of("fish_soup","river_chowder","infernal_stew","chorus_salad");
    private int heat, elapsed, duration;
    private ItemStack target = ItemStack.EMPTY;

    ShipGalley() { super(SIZE); }

    int progress() { return duration == 0 ? 0 : elapsed * 100 / duration; }
    boolean burning() { return heat > 0; }
    boolean cooking() { return heat > 0 && elapsed > 0; }
    ItemStack target() { return target; }
    static int fuel(ItemStack item) { return net.minecraftforge.common.ForgeHooks.getBurnTime(item, RecipeType.SMOKING); }

    private record Meal(ItemStack output, int time) {}

    void tick(net.minecraft.world.level.Level level) {
        if (heat > 0) heat--;
        if (isEmpty()) {
            elapsed = duration = 0;
            target = ItemStack.EMPTY;
            return;
        }
        Meal meal = meal(level);
        if (meal == null || !fits(meal.output())) {
            elapsed = duration = 0;
            target = ItemStack.EMPTY;
            return;
        }
        if (!ItemStack.isSameItemSameTags(target, meal.output()) || duration != meal.time()) elapsed = 0;
        target = meal.output();
        duration = meal.time();
        if (heat == 0) {
            var stack = getItem(FUEL);
            heat = Math.max(0, fuel(stack));
            if (heat == 0) return;
            ItemStack remainder = stack.getCraftingRemainingItem();
            if (!remainder.isEmpty() && stack.getCount() > 1) { heat = 0; return; }
            removeItem(FUEL, 1);
            if (!remainder.isEmpty()) setItem(FUEL, remainder);
        }
        if (++elapsed < duration) return;
        for (int i = 0; i < INGREDIENTS; i++) {
            var input = getItem(i);
            if (input.isEmpty()) continue;
            removeItem(i, 1);
        }
        var result = getItem(RESULT);
        if (result.isEmpty()) setItem(RESULT, target.copy());
        else { result.grow(target.getCount()); setChanged(); }
        elapsed = 0;
    }

    private boolean fits(ItemStack output) {
        var current = getItem(RESULT);
        return current.isEmpty() || ItemStack.isSameItemSameTags(current, output)
            && current.getCount() + output.getCount() <= current.getMaxStackSize();
    }

    private Meal meal(net.minecraft.world.level.Level level) {
        int count = 0;
        ItemStack only = ItemStack.EMPTY;
        for (int i = 0; i < INGREDIENTS; i++) {
            var stack = getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.hasCraftingRemainingItem()) return null;
            count++;
            only = stack;
        }
        var manager = level.getRecipeManager();
        if (count == 0) return null;
        if (count == 1) {
            var input = new SimpleContainer(only);
            return manager.getRecipeFor(RecipeType.SMOKING, input, level)
                .filter(recipe -> onlyFish(input.getItem(0), recipe.getResultItem(level.registryAccess())))
                .map(recipe -> new Meal(recipe.assemble(input,level.registryAccess()),recipe.getCookingTime())).orElse(null);
        }
        var crafting = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            public boolean stillValid(Player player) { return false; }
            public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
        }, 3, 2);
        for (int i = 0; i < INGREDIENTS; i++) crafting.setItem(i, getItem(i));
        for (String dish : DISHES) {
            var recipe = manager.byKey(ForgottenOcean.id(dish)).orElse(null);
            if (recipe instanceof CraftingRecipe r && r.matches(crafting,level))
                return new Meal(r.assemble(crafting,level.registryAccess()),200);
            var fd = manager.byKey(ForgottenOcean.id("compat/farmersdelight/" + dish)).orElse(null);
            if (fd != null && "farmersdelight:cooking".equals(String.valueOf(
                net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(fd.getType()))) && matchesPot(fd))
                return new Meal(fd.getResultItem(level.registryAccess()).copy(),200);
        }
        return null;
    }

    private boolean matchesPot(net.minecraft.world.item.crafting.Recipe<?> recipe) {
        var picker = new net.minecraft.world.entity.player.StackedContents();
        int inputs = 0, bowls = 0;
        for (int i = 0; i < INGREDIENTS; i++) {
            var stack = getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(net.minecraft.world.item.Items.BOWL)) bowls++;
            else { picker.accountStack(new ItemStack(stack.getItem()), 1); inputs++; }
        }
        return bowls == 1 && inputs == recipe.getIngredients().size() && picker.canCraft(recipe,null,1);
    }

    private static boolean onlyFish(ItemStack raw, ItemStack cooked) {
        return !cooked.isEmpty() && cooked.isEdible() && (raw.is(ShipMenu.FISH)
            || raw.is(net.minecraft.tags.ItemTags.FISHES) || net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getKey(raw.getItem()).getNamespace().equals(RiverCraft.ID) && raw.isEdible());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        var items = NonNullList.withSize(SIZE,ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) items.set(i,getItem(i));
        ContainerHelper.saveAllItems(tag,items);
        tag.putInt("Heat",heat);
        tag.putInt("Elapsed",elapsed);
        tag.putInt("Duration",duration);
        tag.put("Target",target.save(new CompoundTag()));
        return tag;
    }

    void load(CompoundTag tag) {
        var items = NonNullList.withSize(SIZE,ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag,items);
        for (int i = 0; i < SIZE; i++) setItem(i,items.get(i));
        heat = Math.max(0,tag.getInt("Heat"));
        duration = Math.max(0,tag.getInt("Duration"));
        elapsed = Mth.clamp(tag.getInt("Elapsed"),0,Math.max(0,duration-1));
        target = ItemStack.of(tag.getCompound("Target"));
    }
}
